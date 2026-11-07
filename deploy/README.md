# Deployment on Azure

The whole app runs on one Azure virtual machine with Docker Compose (`docker-compose.prod.yml` in the project root):

- **web** - Caddy: HTTPS with an automatic Let's Encrypt certificate, the built caregiver panel, and `/api` forwarded to the backend. The only container reachable from outside (ports 80 and 443).
- **backend** - the API; applies the migrations on every start.
- **worker** - the background jobs.
- **postgres** - the database, reachable only inside Docker; its data is in a Docker volume on the VM's disk.

The panel and the API share one address (`https://<DOMAIN>` and `https://<DOMAIN>/api/...`), so no CORS setup is needed. Firebase is still used for login only.

## 1. Azure account (once)

1. In the Azure portal, open the **Azure for Students** subscription.
2. **Team access:** Subscription > Access control (IAM) > Add role assignment > *Contributor* for each teammate, so the server does not depend on one person's login.
3. **Budget alerts:** Cost Management > Budgets > Add: amount 100 USD, alerts at 50% and 80% to the team's emails. When the credit runs out, Azure stops everything.

## 2. Virtual machine

Virtual machines > Create:

| Setting | Value |
|---|---|
| Resource group | new, `grandly` |
| Name | `grandly` |
| Region | an EU region, e.g. Poland Central |
| Image | Ubuntu Server 24.04 LTS |
| Size | **B2s** (2 vCPU, 4 GB RAM); can be resized later in a few minutes |
| Authentication | SSH public key |
| Inbound ports | SSH (22), HTTP (80), HTTPS (443) |
| Disk | Standard SSD, the default 30 GB |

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
```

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
- If the voice-worker needs more memory, resize the VM to **B2ms** (8 GB) for the last weeks: VM > Size. It costs about twice as much.

## Troubleshooting

- **No certificate / the site does not open:** `dc logs web`. Ports 80 and 443 must be open in the VM's Networking, and `DOMAIN` must be exactly the VM's DNS name.
- **API errors:** `dc logs backend`, `dc logs worker`.
- **Google sign-in fails in the panel:** the domain is missing in Firebase's Authorized domains.
- **The Deploy action fails:** its log shows the output of `deploy/update.sh`. `Host key verification failed` means `DEPLOY_KNOWN_HOSTS` does not match the server (e.g. the VM was recreated): repeat step 3 of [Automatic deployment](#automatic-deployment).
