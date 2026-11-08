# The caregiver panel, built once and served by Caddy, which also terminates HTTPS and
# forwards /api to the backend (see Caddyfile). Built by docker-compose.prod.yml.

FROM node:22.14.0-alpine AS build

WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci

COPY . .

# Vite puts these into the built files; none of them is a secret (Firebase web config,
# the public VAPID key, the API address)
ARG VITE_FIREBASE_API_KEY
ARG VITE_FIREBASE_AUTH_DOMAIN
ARG VITE_FIREBASE_PROJECT_ID
ARG VITE_FIREBASE_STORAGE_BUCKET
ARG VITE_FIREBASE_MESSAGING_SENDER_ID
ARG VITE_FIREBASE_APP_ID
ARG VITE_VAPID_PUBLIC_KEY
ARG VITE_API_URL

RUN npm run build


FROM caddy:2.8.4-alpine

COPY --from=build /app/dist /srv
