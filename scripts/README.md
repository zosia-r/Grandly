# Scripts

Testing the caregiver panel on a phone: installing the app (PWA) and Web Push notifications.

A phone needs an **HTTPS** address for both. Over `http://192.168.x.x` you can sign in, but you
cannot install the app or get pushes. So the panel is exposed through a free HTTPS tunnel
(cloudflared).

No IP addresses need to be set anywhere. The panel calls the API on its own address
(`VITE_API_URL=/`), and Vite forwards `/api` to the backend (`server.proxy` in
`web-caregiver/vite.config.ts`). The same setup works on `localhost`, on the LAN address and
through the tunnel, without CORS.

## `dev-phone.ps1`: everything in one command

```
npm run dev:phone                    # from the repository root
npm run dev:phone -- -NoBuild        # skip rebuilding the backend image
npm run dev:phone -- -StopDocker     # also stop the containers at the end
```

The script:

1. Checks Docker and npm, and installs `cloudflared` with winget if it is missing.
2. Sets `VITE_API_URL=/` in `web-caregiver/.env` and checks the VAPID keys.
3. Runs `docker compose up -d --build` (database, backend, worker) and waits for the backend.
4. Starts `npm run dev -- --host` in a separate window.
5. Opens the tunnel and prints its `https://….trycloudflare.com` address, the domain to add in
   Firebase (also copied to the clipboard) and the address to open on the phone.

Press Enter or Ctrl+C to close the tunnel and Vite. The containers keep running.

## The same steps by hand

1. In `web-caregiver/.env`, set `VITE_API_URL=/`.
2. From the repository root, run `docker compose up -d --build`.
3. In `web-caregiver`, run `npm run dev -- --host`.
4. Run `cloudflared tunnel --url http://127.0.0.1:5173` and copy the `https://….trycloudflare.com`
   address from its output.
5. In Firebase Console → Authentication → Settings → **Authorized domains**, add the tunnel's
   domain. Google sign-in needs this; e-mail and password sign-in works without it. The domain
   changes on every run.
6. On the phone, open the tunnel's address (it may need ~30 s to start working), then:
   - Android (Chrome): menu → *Install app*
   - iPhone (Safari, iOS 16.4+): *Share → Add to Home Screen*, then open the app from its icon.
     iOS has no push in a Safari tab.
7. Open *Powiadomienia* and turn notifications on.

## `simulate_alert.py`: send a test push

This script creates an alert for one of a caregiver's seniors and pushes it right away. The
alert also shows up in the panel's list.

```
backend\venv\Scripts\python scripts\simulate_alert.py SOS --caregiver-email you@gmail.com --senior Anna
```

- The type is `SOS` (default), `NO_WAKE_UP`, `MISSED_TASK` or `LATE_COMPLETION`. The last two
  need a stored occurrence for the senior, e.g. from `seed_demo`.
- `--senior` takes the **first name** only.
- Without `--caregiver-email`, the alert goes to the account that turned notifications on last.
- It needs the database running, plus `VAPID_PRIVATE_KEY` and `VAPID_SUBJECT` in `.env`.
  `VAPID_SUBJECT` must be a real `mailto:` address, because Apple rejects `localhost`.
