# Village Seva backend

## API
| Method | Path | Token | Use |
|---|---|---|---|
| POST | /api/devices | no | silent first-launch registration |
| POST | /api/devices/recover | no | `{code}` restore on a new phone |
| POST | /api/devices/refresh | yes | renew token |
| GET | /api/services?lat&lng&radiusKm&category&q | no | browse, nearest first |
| GET | /api/services/mine | yes | my posts |
| POST / PUT / DELETE | /api/services[/{id}] | yes | manage my posts |
| POST | /api/services/image | yes | upload optional JPEG, PNG or WebP as multipart field `file` |
| POST | /api/services/{id}/report | yes | report |
| POST | /api/requests | yes | send request |
| GET | /api/requests/sent, /incoming | yes | customer / provider lists |
| PATCH | /api/requests/{id} | yes | `{status}` |
| GET | /api/health | no | wake / check |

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

## Mobile OTP authentication

Set `TEXTBEE_API_KEY` in the Render service environment. The key stays on the backend. The Android device registered with TextBee must be online and have SMS permission and an active SIM.

- `POST /api/auth/otp/send` — JSON body: `{ "phoneNumber": "+919876543210" }`
- `POST /api/auth/otp/verify` — JSON body: `{ "phoneNumber": "+919876543210", "code": "123456" }`

Codes expire after five minutes. Requests are limited to five per phone per hour, with a 60-second resend delay and five verification attempts. A verified phone is linked to the current device token when possible; otherwise a phone-linked device is created. Existing device-token authentication remains supported.
