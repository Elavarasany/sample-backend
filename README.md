# Village Seva backend

## API
| Method | Path | Token | Use |
|---|---|---|---|
| POST | /api/devices | no | legacy anonymous first-launch registration (temporary) |
| POST | /api/devices/recover | no | legacy `{code}` restore (temporary) |
| POST | /api/devices/refresh | yes | renew token |
| POST | /api/auth/firebase | no | verify Firebase Phone Auth ID token and exchange it for the app JWT |
| GET | /api/services?lat&lng&radiusKm&category&q | no | browse, nearest first |
| GET | /api/services/mine | yes | my posts |
| POST / PUT / DELETE | /api/services[/{id}] | yes | manage my posts |
| POST | /api/services/image | yes | upload optional JPEG, PNG or WebP as multipart field `file` |
| POST | /api/services/{id}/report | yes | report |
| POST | /api/requests | yes | send request |
| GET | /api/requests/sent, /incoming | yes | customer / provider lists |
| PATCH | /api/requests/{id} | yes | `{status}` |
| GET | /api/health | no | wake / check |

## Firebase Phone Authentication

1. Create/use the Firebase project whose console display name is `villageseva` and enable **Authentication > Phone**. Configure the SMS region policy for the countries you support.
2. In Firebase Project settings > Service accounts, generate a service-account JSON key for that same Firebase project.
3. In Render, add `FIREBASE_SERVICE_ACCOUNT_JSON` and paste the complete service-account JSON as the secret value. Never commit this JSON or put it in the Vite frontend. The Admin SDK reads the project ID from the service-account credentials; Firebase display name and project ID are separate.
4. After the frontend completes Firebase OTP verification, POST `{ "idToken": "<Firebase ID token>", "existingToken": "<optional current Village Seva app JWT>" }` to `/api/auth/firebase`. `existingToken` links the current anonymous device record to the verified Firebase UID so existing posts are preserved. The response contains the Village Seva app `token`, `deviceId`, `phoneNumber`, and `newUser` flag. Continue sending the returned app token as `Authorization: Bearer <token>` to existing APIs.
5. The backend accepts only Firebase ID tokens whose sign-in provider is `phone` and whose verified phone number is present. It never trusts a phone number or role supplied by the client. New accounts have no elevated role.
6. During migration, old `/api/devices` and `/api/devices/recover` routes remain enabled for the currently deployed frontend. Once the frontend has been switched to Firebase login and verified, set `ALLOW_LEGACY_DEVICE_LOGIN=false` in Render. Those two legacy routes will then return HTTP 410. Do not leave anonymous registration enabled after the OTP cutover.

## Deploy
1. TiDB Cloud: create a free cluster in Singapore, run `CREATE DATABASE village_seva;`, copy host, user, password. Tables are created on first start.
2. Push this folder to GitHub. Render: New > Web Service > the repo > Docker, region Singapore.
3. Add the variables from `.env.example` in Render. Health check path: /api/health
4. Vercel: deploy the React app with VITE_API_URL set to the Render URL; add the Vercel URL to ALLOWED_ORIGINS.

Local run: set the variables in your terminal, then `mvn spring-boot:run` (Java 21).

## Optional service photos

Set `IMAGEKIT_PRIVATE_KEY` in the backend environment to enable uploads. Obtain it from the ImageKit dashboard under Developer > API Keys. Keep the key in the backend environment and restart the service after setting it. The frontend needs no ImageKit key. The upload response URL is saved with the post and loaded directly by the app. Posts without a photo use the category artwork. Images can be replaced or removed while editing a post. Maximum upload size is 5 MB.

`ddl-auto=update` is convenient to start; it never removes or renames columns. Move to Flyway once real users have data.

## APK (in the React project)
    npm i @capacitor/core @capacitor/android
    npm i -D @capacitor/cli
    npx cap init "Village Seva" com.yourname.villageseva --web-dir=dist
    npm run build && npx cap add android && npx cap sync && npx cap open android
In android/app/src/main/AndroidManifest.xml add ACCESS_COARSE_LOCATION and ACCESS_FINE_LOCATION permissions.
In Android Studio: Build > Generate Signed App Bundle / APK. Keep the keystore file safe; updates need the same one.
After any front-end change: `npm run build && npx cap sync`, raise versionCode, rebuild.
