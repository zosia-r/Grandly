# Starts the whole dev environment for testing the caregiver panel on a phone:
#   database + backend + worker (docker compose), the panel (Vite) and an HTTPS tunnel (cloudflared).
# The tunnel gives the panel an https:// address, which a phone needs to install the app (PWA)
# and to receive push notifications; Vite forwards /api to the backend, so one tunnel is enough.
#
# Usage, from the repository root:
#   npm run dev:phone
#   powershell -ExecutionPolicy Bypass -File scripts/dev-phone.ps1 [-NoBuild] [-StopDocker]
#
# -NoBuild     do not rebuild the backend image (faster when the backend code has not changed)
# -StopDocker  also stop the containers when the script ends

[CmdletBinding()]
param(
  [switch]$NoBuild,
  [switch]$StopDocker
)

# Native tools (docker, npm) write progress to stderr; 'Stop' would turn that into errors in PowerShell 5.1
$ErrorActionPreference = 'Continue'

$Root = Split-Path -Parent $PSScriptRoot
$WebDir = Join-Path $Root 'web-caregiver'
$RootEnv = Join-Path $Root '.env'
$WebEnv = Join-Path $WebDir '.env'
$ComposeFile = Join-Path $Root 'docker-compose.yml'
$LogDir = Join-Path $env:TEMP 'zpi-dev-phone'
$VitePort = 5173
$BackendUrl = 'http://127.0.0.1:8000/'

function Step($text) { Write-Host "`n==> $text" -ForegroundColor Cyan }
function Ok($text) { Write-Host "    $text" -ForegroundColor Green }
function Warn($text) { Write-Host "    ! $text" -ForegroundColor Yellow }
function Fail($text) { Write-Host "`nERROR: $text" -ForegroundColor Red; exit 1 }

function Read-DotEnv($path) {
  $values = @{}
  if (Test-Path $path) {
    foreach ($line in Get-Content $path) {
      if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)$') {
        $values[$Matches[1]] = $Matches[2].Trim().Trim('"').Trim("'")
      }
    }
  }
  return $values
}

function Set-DotEnvValue($path, $key, $value) {
  $found = $false
  $lines = @(Get-Content $path | ForEach-Object {
      if ($_ -match "^\s*$key\s*=") { $found = $true; "$key=$value" } else { $_ }
    })
  if (-not $found) { $lines += "$key=$value" }
  # UTF-8 without BOM, like the rest of the .env files
  [IO.File]::WriteAllLines($path, [string[]]$lines)
}

function Get-LanIp {
  # The adapter with a default gateway is the one the phone shares a network with (skips Docker/WSL adapters)
  $config = Get-NetIPConfiguration |
    Where-Object { $_.IPv4DefaultGateway -and $_.NetAdapter.Status -eq 'Up' } |
    Select-Object -First 1
  if ($config) { return ($config.IPv4Address | Select-Object -First 1).IPAddress }
  return $null
}

function Test-PortListening($port) {
  return [bool](Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue)
}

function Find-Cloudflared {
  $command = Get-Command cloudflared -ErrorAction SilentlyContinue
  if ($command) { return $command.Source }
  foreach ($candidate in @("${env:ProgramFiles(x86)}\cloudflared\cloudflared.exe", "$env:ProgramFiles\cloudflared\cloudflared.exe")) {
    if (Test-Path $candidate) { return $candidate }
  }
  return $null
}

$viteProcess = $null
$tunnelProcess = $null

try {
  # ---------------------------------------------------------------- checks
  Step 'Checking tools and configuration'

  if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { Fail 'Docker is not installed (Docker Desktop).' }
  docker info *> $null
  if ($LASTEXITCODE -ne 0) { Fail 'Docker is not running - start Docker Desktop and run the script again.' }
  Ok 'Docker is running'

  if (-not (Get-Command npm -ErrorAction SilentlyContinue)) { Fail 'Node.js / npm is not installed.' }
  Ok 'npm is available'

  $cloudflared = Find-Cloudflared
  if (-not $cloudflared) {
    Warn 'cloudflared is missing - installing it with winget (one time only)'
    winget install --id Cloudflare.cloudflared -e --accept-source-agreements --accept-package-agreements
    $env:Path = [Environment]::GetEnvironmentVariable('Path', 'Machine') + ';' + [Environment]::GetEnvironmentVariable('Path', 'User')
    $cloudflared = Find-Cloudflared
    if (-not $cloudflared) { Fail 'Could not install cloudflared. Install it by hand: winget install Cloudflare.cloudflared' }
  }
  Ok "cloudflared: $cloudflared"

  if (-not (Test-Path $RootEnv)) { Fail "Missing $RootEnv (copy .env.example and fill it in)." }
  if (-not (Test-Path $WebEnv)) { Fail "Missing $WebEnv (Firebase settings of the panel)." }

  $rootValues = Read-DotEnv $RootEnv
  $webValues = Read-DotEnv $WebEnv

  # The panel calls the API on its own address; Vite forwards /api to the backend (vite.config.ts),
  # so the same build works on localhost, on the LAN address and through the tunnel, without CORS
  if ($webValues['VITE_API_URL'] -ne '/') {
    Set-DotEnvValue $WebEnv 'VITE_API_URL' '/'
    Ok "web-caregiver/.env: VITE_API_URL=/ (was: $($webValues['VITE_API_URL']))"
  } else {
    Ok 'web-caregiver/.env: VITE_API_URL=/'
  }

  $pushReady = $true
  if (-not $webValues['VITE_VAPID_PUBLIC_KEY']) { Warn 'web-caregiver/.env has no VITE_VAPID_PUBLIC_KEY - push notifications will not work'; $pushReady = $false }
  if (-not $rootValues['VAPID_PRIVATE_KEY']) { Warn '.env has no VAPID_PRIVATE_KEY - the backend will not send pushes'; $pushReady = $false }
  $subject = $rootValues['VAPID_SUBJECT']
  if (-not $subject) {
    Warn '.env has no VAPID_SUBJECT - the backend will not send pushes'; $pushReady = $false
  } elseif ($subject -notmatch '^(mailto:|https://)' -or $subject -match 'localhost') {
    Warn "VAPID_SUBJECT='$subject' - Apple rejects it; use a real mailto: address or https:// URL"
  }
  if ($pushReady) { Ok 'VAPID keys are set' }

  $lanIp = Get-LanIp
  if ($lanIp) { Ok "Computer's LAN address: $lanIp" } else { Warn 'Could not find the LAN address (is the computer on Wi-Fi/Ethernet?)' }

  if (Test-PortListening $VitePort) {
    Fail "Port $VitePort is already taken - close the running 'npm run dev' and run the script again."
  }

  New-Item -ItemType Directory -Force $LogDir | Out-Null

  # ---------------------------------------------------------------- docker
  Step 'Starting the database, backend and worker (docker compose)'
  $composeArgs = @('compose', '-f', $ComposeFile, 'up', '-d')
  if (-not $NoBuild) { $composeArgs += '--build' }
  docker @composeArgs
  if ($LASTEXITCODE -ne 0) { Fail 'docker compose up failed - see the output above.' }

  Write-Host '    Waiting for the backend' -NoNewline
  $backendUp = $false
  for ($i = 0; $i -lt 90; $i++) {
    try {
      Invoke-WebRequest $BackendUrl -UseBasicParsing -TimeoutSec 2 | Out-Null
      $backendUp = $true
      break
    } catch {
      Write-Host '.' -NoNewline
      Start-Sleep -Seconds 2
    }
  }
  Write-Host ''
  if (-not $backendUp) { Fail 'The backend did not start in 3 minutes. Logs: docker compose logs backend' }
  Ok 'Backend is running at http://localhost:8000 (Swagger: /docs)'

  # ---------------------------------------------------------------- vite
  Step 'Starting the caregiver panel (npm run dev -- --host)'
  if (-not (Test-Path (Join-Path $WebDir 'node_modules'))) {
    Push-Location $WebDir
    npm install
    $installExit = $LASTEXITCODE
    Pop-Location
    if ($installExit -ne 0) { Fail 'npm install failed.' }
  }

  # Its own window, so the Vite output stays visible; --strictPort, because the tunnel points at 5173
  $viteProcess = Start-Process powershell -WorkingDirectory $WebDir -PassThru -ArgumentList @(
    '-NoExit', '-Command',
    "`$Host.UI.RawUI.WindowTitle = 'Grandly - Vite'; npm run dev -- --host --strictPort --port $VitePort"
  )

  $viteUp = $false
  for ($i = 0; $i -lt 60; $i++) {
    if (Test-PortListening $VitePort) { $viteUp = $true; break }
    if ($viteProcess.HasExited) { break }
    Start-Sleep -Seconds 1
  }
  if (-not $viteUp) { Fail 'Vite did not start - see its window.' }
  Ok "Panel is running at http://localhost:$VitePort"

  # ---------------------------------------------------------------- tunnel
  Step 'Opening the HTTPS tunnel (cloudflared)'
  $tunnelLog = Join-Path $LogDir 'cloudflared.log'
  Remove-Item $tunnelLog, "$tunnelLog.out" -ErrorAction SilentlyContinue
  $tunnelProcess = Start-Process $cloudflared -NoNewWindow -PassThru `
    -ArgumentList @('tunnel', '--no-autoupdate', '--url', "http://127.0.0.1:$VitePort") `
    -RedirectStandardError $tunnelLog -RedirectStandardOutput "$tunnelLog.out"

  $tunnelUrl = $null
  for ($i = 0; $i -lt 60; $i++) {
    Start-Sleep -Seconds 1
    if ($tunnelProcess.HasExited) { break }
    try {
      $match = Select-String -Path $tunnelLog -Pattern 'https://[a-z0-9-]+\.trycloudflare\.com' -ErrorAction Stop | Select-Object -First 1
      if ($match) { $tunnelUrl = $match.Matches[0].Value; break }
    } catch { }
  }
  if (-not $tunnelUrl) { Fail "Could not open the tunnel. Log: $tunnelLog" }
  $tunnelHost = ([Uri]$tunnelUrl).Host
  Ok "Tunnel: $tunnelUrl"

  # ---------------------------------------------------------------- instructions
  $projectId = $webValues['VITE_FIREBASE_PROJECT_ID']
  $firebaseUrl = if ($projectId) { "https://console.firebase.google.com/project/$projectId/authentication/settings" } else { 'Firebase Console -> Authentication -> Settings' }
  try { Set-Clipboard -Value $tunnelHost } catch { }

  Write-Host ''
  Write-Host '=====================================================================' -ForegroundColor Green
  Write-Host ' Everything is running' -ForegroundColor Green
  Write-Host '=====================================================================' -ForegroundColor Green
  Write-Host ''
  Write-Host ' 1. Firebase - add the tunnel domain (it is in your clipboard):' -ForegroundColor White
  Write-Host "      $tunnelHost" -ForegroundColor Yellow
  Write-Host "    $firebaseUrl"
  Write-Host '    -> Authorized domains -> Add domain'
  Write-Host '    Needed for signing in with Google; e-mail and password works without it.'
  Write-Host '    The domain is new on every run - remove the old ones from time to time.'
  Write-Host ''
  Write-Host ' 2. On the phone open (HTTPS - app install and push work):' -ForegroundColor White
  Write-Host "      $tunnelUrl" -ForegroundColor Yellow
  Write-Host '    If the page does not open right away, wait ~30 s (the new domain is propagating).'
  Write-Host '    Android (Chrome): menu -> Install app'
  Write-Host '    iPhone (Safari):  Share -> Add to Home Screen, then open the app from its icon'
  Write-Host '    Then: Powiadomienia -> enable notifications.'
  Write-Host ''
  if ($lanIp) {
    Write-Host ' 3. Same Wi-Fi without the tunnel (sign-in only; no install, no push):' -ForegroundColor White
    Write-Host "      http://${lanIp}:$VitePort" -ForegroundColor Yellow
    Write-Host '    If it does not open, allow port 5173 in Windows Firewall (private network).'
    Write-Host ''
  }
  Write-Host ' On the computer: http://localhost:5173   Swagger: http://localhost:8000/docs'
  Write-Host " Tunnel log: $tunnelLog"
  Write-Host ''

  Read-Host 'Press Enter to stop the tunnel and the panel'
}
finally {
  # Also runs on Ctrl+C
  if ($tunnelProcess -and -not $tunnelProcess.HasExited) { Stop-Process -Id $tunnelProcess.Id -Force -ErrorAction SilentlyContinue }
  if ($viteProcess -and -not $viteProcess.HasExited) { taskkill /T /F /PID $viteProcess.Id *> $null }
  if ($StopDocker) {
    Write-Host 'Stopping the containers...'
    docker compose -f $ComposeFile stop
  } elseif ($viteProcess) {
    Write-Host 'The containers keep running (docker compose stop, or run the script with -StopDocker).'
  }
}
