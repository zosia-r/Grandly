# Deployment on Azure

The whole app runs on one Azure virtual machine with Docker Compose (`docker-compose.prod.yml` in the project root):

- **web** - Caddy: HTTPS with an automatic Let's Encrypt certificate, the built caregiver panel, and `/api` forwarded to the backend. The only container reachable from outside (ports 80 and 443).
- **backend** - the API; applies the migrations on every start.
- **worker** - the background jobs.
- **voice-worker** - processes the voice exercise sessions (speech recognition, features, the model); see [Voice-worker](#voice-worker).
- **postgres** - the database, reachable only inside Docker; its data is in a Docker volume on the VM's disk.

The panel and the API share one address (`https://<DOMAIN>` and `https://<DOMAIN>/api/...`), so no CORS setup is needed. Firebase is still used for login only.

## 1. Azure account (once)

1. In the Azure portal, open the **Azure for Students** subscription.
2. **Budget alerts:** Cost Management > Budgets > Add: amount 100 USD, alerts at 50% and 80% to the team's emails. When the credit runs out, Azure stops everything.

## 2. Virtual machine

Virtual machines > Create:

| Setting | Value |
|---|---|
| Resource group | new, `grandly` |
| Name | `grandly` |
| Region | an EU region, e.g. Poland Central |
| Image | Ubuntu Server 24.04 LTS |
| Size | **B2s_v2** (2 vCPU Intel, 8 GB RAM), for the voice-worker; without it B2s (4 GB) is enough. Can be resized later in a few minutes |
| Authentication | SSH public key |
| Inbound ports | SSH (22), HTTP (80), HTTPS (443) |
| Disk | Standard SSD, **64 GB** (the voice-worker's image and models take ~10 GB); without it the default 30 GB |

After it is created:

- **Address:** the VM's Public IP address > Configuration > *DNS name label* `grandly`. The server is then at `grandly.<region>.cloudapp.azure.com`; this is the `DOMAIN`.
- **SSH only from your network (recommended):** Networking > the SSH rule > Source: *My IP address*.

## 3. Prepare the server (once)

```
ssh azureuser@<DOMAIN>

# Docker, from the official install script
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker $USER
exit   # log in again so the group applies

# 2 GB of swap: building the images needs more than the 4 GB of RAM at times
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile
sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab

git clone https://github.com/zosia-r/zpi.git
cd zpi
mkdir secrets
```

If the repository is private, clone with a read-only GitHub deploy key or a fine-grained token.

From your own computer, copy the Firebase service account key to the server:

```
scp secrets/grandly-zpi-firebase-adminsdk-....json azureuser@<DOMAIN>:zpi/secrets/
```

## 4. Settings

On the server:

```
cp deploy/.env.example deploy/.env
nano deploy/.env
```

- `DOMAIN` - the address from step 2.
- `POSTGRES_PASSWORD` - a long random password; `openssl rand -hex 24` gives one. Use only letters and digits: the password becomes part of a database URL.
- `FIREBASE_CREDENTIALS_PATH` - `./secrets/<the key's file name>`.
- `VAPID_*` - a **new pair for production**, generated on your computer with `python -m app.core.vapid_keys` (from the `backend` folder). Keep it: a new pair later means every browser has to turn notifications on again.
- `VITE_FIREBASE_*` - the same values as in your `web-caregiver/.env`.
- `PHOTO_STORAGE_BACKEND=azure` - profile photos in a private container of the same storage account as the voice recordings. Create it first: the storage account > Containers > + Container, name `profile-photos`, access level *Private*. Keep any lifecycle rule of the recordings limited to the `voice-recordings` container.

`deploy/.env` is git-ignored; it holds the database password and the VAPID private key.

## 5. Start

```
alias dc='docker compose -f docker-compose.prod.yml --env-file deploy/.env'
echo "alias dc='docker compose -f docker-compose.prod.yml --env-file deploy/.env'" >> ~/.bashrc

dc up -d --build
dc ps
dc logs -f web      # Caddy gets the certificate within a minute
```

Then open `https://<DOMAIN>`.

**Firebase login:** Firebase console > Authentication > Settings > Authorized domains > add `<DOMAIN>`. Without it Google sign-in in the panel fails.

**Mobile app:** set the backend address to `https://<DOMAIN>`.

**Demo data:** sign in to the panel once, then:

```
dc exec backend python -m app.db.seed_demo
dc exec backend python -m app.db.seed_voice    # voice report history for two more seniors
```

## Voice-worker

Takes the voice sessions the phones closed, one at a time, and writes the features and the score; the
recordings are deleted from the storage right after. It needs an 8 GB Intel size, **B2s_v2** (loading Whisper
takes ~6.2 GB for a few seconds) and ~15 GB of free disk. A bigger disk: stop the VM, Disks > the disk >
Size + performance, start it again; Ubuntu grows its partition by itself.

**Nothing to run on the server.** The first deployment with it builds its image (torch and the ML packages; the
Deploy action allows an hour). On its first start the worker downloads its models (~4.5 GB, a few minutes)
into the `voice_models` volume, then works offline. It picks the Whisper precision by the memory it finds:
int16 on 8 GB, int8 on less (peak ~3.9 GB, slightly further from the trained model, see
`ml/src/grandly_ml/config.py`); `VOICE_ASR_COMPUTE_TYPE` in `deploy/.env` sets it instead. int16 needs an
**Intel** processor (Whisper's CTranslate2 does it with Intel MKL only): take an Intel size such as
**B2s_v2**, not an AMD one with an "a" (B2as_v2). On AMD the worker logs a warning and uses int8. Later updates
rebuild only the code layers, in seconds; only a change of `ml/requirements.txt` takes long again.

**Checking it on GitHub:** the log of every Deploy run ends with the server's free disk and memory,
the voice-worker's state and its last 40 log lines. To see them now: Actions > Deploy > Run workflow (it
changes nothing when `main` has not changed), then the step "Update the server". On the server: `dc logs -f
voice-worker`.

**Logs:** at the start the machine (CPUs, memory, swap, free disk) and the precision chosen; then one line
per session and per stage, with the time and the memory, e.g.

```
Session 53ae…: attempt 1, recordings SFT, PFT, CTD
  Whisper loaded                        29 s   memory 3.62 GB, peak 6.18 GB
  SFT transcribed                      100 s   ...
Session 53ae… done in 838 s
Deleted 3 recording(s)
```

Nothing of what the senior said is logged, nor the score (it is in the database only). Once a day the worker also
deletes recording files nothing refers to any more (left by a failed delete); it logs how many.

**Stopping and updates:** `dc stop`, `dc restart` or a deployment give the session in progress back to the
queue at once; it starts again from the beginning, the attempt not counted. A session left behind by a
worker that died (killed, the VM restarted) goes back after 2 hours. A session that fails 3 times is
`FAILED` (`voice.sessions.last_error` says why) and its recordings are deleted.

**Out of memory** (the state shows it restarting, its log ends abruptly after "Whisper loaded" or a
transcription): set `VOICE_ASR_COMPUTE_TYPE=int8` in `deploy/.env` and `dc up -d voice-worker`.

**Turning it off** (e.g. back on B2s): `dc stop voice-worker`; the sessions wait in the queue.

## Updating

Once [automatic deployment](#automatic-deployment) is set up, every merge to `main` updates the server. By hand, on the server:

```
~/zpi/deploy/update.sh
```

It pulls `main`, rebuilds what changed and removes old images. The backend applies new migrations when it starts.

## Automatic deployment

The `Deploy` GitHub Action (`.github/workflows/deploy.yml`) connects to the server after every merge to `main` and runs `deploy/update.sh`, then checks that the site answers. It can also be started by hand: Actions > Deploy > Run workflow. Until `DEPLOY_HOST` is set it is skipped.

GitHub gets its own SSH key, which the server lets run **only** `deploy/update.sh`: a leaked key could do nothing but a normal deployment.

1. On your computer, create the key pair (no passphrase, GitHub has to use it unattended):

   ```
   ssh-keygen -t ed25519 -N "" -C "github-deploy" -f grandly-deploy
   ```

2. On the server, allow the public key (`grandly-deploy.pub`) for the script only: add one line to `~/.ssh/authorized_keys`, the word `restrict` and the command in front of the key:

   ```
   command="/home/azureuser/zpi/deploy/update.sh",restrict ssh-ed25519 AAAA... github-deploy
   ```

3. On your computer, get the server's own key, so GitHub can check it is talking to our server:

   ```
   ssh-keyscan <DOMAIN>
   ```

4. In the repository on GitHub: Settings > Secrets and variables > Actions (needs admin rights to the repository):
   - **Secrets:** `DEPLOY_SSH_KEY` = the whole content of the private key file `grandly-deploy`; `DEPLOY_KNOWN_HOSTS` = the output of step 3.
   - **Variables:** `DEPLOY_HOST` = `<DOMAIN>`; `DEPLOY_USER` = `azureuser`.

5. Delete both `grandly-deploy` files from your computer; the key now lives only in GitHub and the server.

6. Test it: Actions > Deploy > Run workflow.

To turn it off, delete the `DEPLOY_HOST` variable.

## Backup

```
dc exec -T postgres pg_dump -U <POSTGRES_USER> <POSTGRES_DB> > backup-$(date +%F).sql
```

Copy the file to your computer with `scp`. To restore it into an empty database: `dc exec -T postgres psql -U <POSTGRES_USER> <POSTGRES_DB> < backup.sql`.

## Saving the credit

- When nobody needs the server (e.g. for a few days), **Stop** the VM in the portal. A stopped (*deallocated*) VM costs only its disk and IP address, a few dollars a month. After **Start** everything comes back by itself (`restart: always`), at the same address.
- An 8 GB size costs about twice as much as a 4 GB one. When the voice sessions are not needed for a while, `dc stop voice-worker` and resize the VM to **B2s** (VM > Size); back to B2s_v2 before starting it again.

## Troubleshooting

- **No certificate / the site does not open:** `dc logs web`. Ports 80 and 443 must be open in the VM's Networking, and `DOMAIN` must be exactly the VM's DNS name.
- **API errors:** `dc logs backend`, `dc logs worker`.
- **Google sign-in fails in the panel:** the domain is missing in Firebase's Authorized domains.
- **The Deploy action fails:** its log shows the output of `deploy/update.sh`. `Host key verification failed` means `DEPLOY_KNOWN_HOSTS` does not match the server (e.g. the VM was recreated): repeat step 3 of [Automatic deployment](#automatic-deployment).
