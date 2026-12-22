# Stockroom

A home inventory app. Scan the barcode on anything you own, and Stockroom
keeps track of what you have, where it is, and when it expires or runs low.

**Status:** in progress. The API is written, and the Android app stores
everything on the phone and scans barcodes. Next are sign-in and sync.

## Layout

| Folder | What it holds |
| --- | --- |
| `api/` | TypeScript API backed by Postgres |
| `android/` | Android app in Kotlin and Jetpack Compose |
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
- **Scanning.** The camera reads barcodes and looks up their names in
  [Open Food Facts](https://world.openfoodfacts.org). For things without a
  barcode, it suggests names from what it recognizes and from the print on the
  package. Pictures never leave the phone.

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

## Run the Android app

Open `android/` in Android Studio and press Run. Or, from a terminal with the
Android SDK installed:

```sh
cd android
./gradlew installDebug        # on a connected phone or emulator
./gradlew testDebugUnitTest   # no phone needed
```

## Deploy to AWS

Pushes to `main` deploy through GitHub Actions once this one-time setup is done.
Until then, the deploy job is skipped.

1. Create a [Neon](https://neon.com) project and copy its **pooled** connection
   string into AWS Parameter Store:

   ```sh
   aws ssm put-parameter --name /stockroom/database-url --type SecureString --value "postgres://..."
   ```

2. From `infra/`, prepare the AWS account and create the role GitHub uses:

   ```sh
   npm install
   export AUTH_ISSUER=https://YOUR_TENANT.us.auth0.com/ AUTH_AUDIENCE=stockroom-api
   npm run cdk -- bootstrap
   npm run cdk -- deploy StockroomGitHubDeploy
   ```

3. In the GitHub repository's Actions variables, set `AWS_DEPLOY_ROLE_ARN` (printed
   by the last command), `AWS_REGION`, `AUTH_ISSUER` and `AUTH_AUDIENCE`. To get
   alarm emails, also add an `ALARM_EMAIL` secret.

## Credits

- Product data from [Open Food Facts](https://world.openfoodfacts.org), under the
  [Open Database License](https://opendatacommons.org/licenses/odbl/1-0/).
- Object recognition uses Google's EfficientNet-Lite0 model, trained on ImageNet
  and published for
  [MediaPipe](https://ai.google.dev/edge/mediapipe/solutions/vision/image_classifier)
  under the Apache License 2.0.
