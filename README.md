# Stockroom

A home inventory app. Scan the barcode on anything you own, and Stockroom
keeps track of what you have, where it is, and when it expires or runs low.

**Status:** in progress. The API is being built first, then the Android app.

## Layout

| Folder | What it holds |
| --- | --- |
| `api/` | TypeScript API backed by Postgres |
| `infra/` | AWS setup in CDK: Lambda, API Gateway, alarms and a dashboard |

## How it works

- **Sign-in.** Auth0 issues an access token, and the API checks its signature,
  issuer, audience and expiry on every request.
- **Data stays separate.** Every query is limited to the signed-in user, and the
  database keys stop an item from pointing at another user's location.
- **Offline first.** Devices create their own ids and work offline. `POST /v1/sync`
  sends their changes and returns what they missed.
- **Sync conflicts.** Every write gives the changed rows a new version number. A
  device says which version it edited, and if the row has changed since, the
  server's copy wins and the device is told.

The full API is described in [`api/openapi.json`](api/openapi.json), which is
generated from the same schemas that validate requests.

## Run the API

You need Node 24, Docker and an Auth0 tenant with an API set up in it.

```sh
docker compose up -d
cd api
npm install
cp .env.example .env   # then fill in the Auth0 values
npm run migrate
npm run dev
```

The tests create their own database and sign their own tokens, so they only need
Postgres running:

```sh
npm test
```
