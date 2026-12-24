# Stockroom

A home inventory app. Scan the barcode on anything you own, or a whole
receipt, and Stockroom keeps track of what you have, where it is, and when it expires or runs low.

**Status:** in progress. The API is written. The Android app scans
barcodes and receipts, works offline, and can sign in and sync. Next is putting the API online.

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
  server's copy wins and the device is told. The Android sync code is
  [tested](.github/workflows/sync.yml) with two phones against the real API.
- **Scanning.** The camera reads barcodes and looks up their names in
  [Open Food Facts](https://world.openfoodfacts.org). For things without a
  barcode, it suggests names from what it recognizes and from the print on the
  package. Pictures never leave the phone.
- **Cook mode.** Shows the recipes you can make with what you have. Measured ingredients such as
  milk, oil and spices can be subtracted with one tap as you cook, and undone. When you're done,
  you check what else to subtract. For this, the app asks once how much a full container
  holds and how full it is. Going between cups and ounces is approximate. How full things are
  stays on the phone, but quantities still sync.
- **Receipts.** Take a photo of a receipt, or upload a picture or PDF, to add everything on it
  at once. You check the names, amounts and places before anything is saved. Receipts are
  read on the phone, and the photo is deleted afterwards.
- **Meals.** Record what you eat each day, with calories, protein, carbs, fat and fiber that you type in, and a photo
  if you like. Meals without one get a simple drawing that matches the name. They stay on the phone
  and aren't synced.
- **Expiry estimates.** New food gets a suggested expiry date, counted from the day
  it's added. The app works out what the food is from its name or Open Food Facts
  categories, and how it's stored from the name of its location. The times are based
  on the USDA's [FoodKeeper data](https://catalog-old.data.gov/dataset/fsis-foodkeeper-data).
  For food it doesn't know, you check off what's in it, and it goes by whichever part
  spoils first. It remembers your answer on that phone.
- **Recipes.** Open a PDF and highlight a recipe, then scan it or type it in. You check
  what was read before it's saved, and the app lists what you can cook with what you have.
  PDFs are read on the phone, and recipes aren't synced yet.

The full API is described in [`api/openapi.json`](api/openapi.json), which is
generated from the same schemas that validate requests.

## Set up sign-in

The Android app works without this, but it can't sign in or sync. In the
[Auth0 dashboard](https://manage.auth0.com):

1. Under **Applications > APIs**, create an API with the identifier
   `stockroom-api`. In its settings, turn on **Allow Offline Access**, so people
   stay signed in.
2. Under **Applications > Applications**, create a **Native** application. In its
   settings, add this to **Allowed Callback URLs**, with your own domain:

   ```
   stockroom://YOUR_TENANT.us.auth0.com/android/com.reillyfarrell.stockroom/callback
   ```

3. Put the application's domain and client ID in `android/gradle.properties`.
   They aren't secret. The client secret isn't used, so leave it in Auth0.

## Run the API

You need Node 24, Docker and the Auth0 API from the last section.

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
./gradlew createDebugUnitTestCoverageReport   # also shows which lines are tested
```

To sync an emulator with an API on the same computer, set
`stockroom.apiUrl=http://10.0.2.2:3000` in `android/gradle.properties`. Only debug
builds allow this, since every other address needs HTTPS.

The sync tests are skipped unless they have an API to talk to. With Postgres
running, start one that signs its own tokens, then point the tests at it:

```sh
npm run test-server           # in api/
STOCKROOM_TEST_API=http://127.0.0.1:3999 ./gradlew testDebugUnitTest --tests '*SyncEngineTest'   # in android/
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
