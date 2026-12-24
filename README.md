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

## Firebase phone OTP authentication

The React app verifies the SMS code with Firebase Phone Authentication. After OTP verification, it sends the resulting Firebase ID token to the backend:

```http
POST /api/auth/firebase
Content-Type: application/json

{
  "idToken": "<Firebase ID token>",
  "appToken": "<optional existing Village Seva app JWT>"
}
```

The backend verifies the ID token with Firebase Admin (including revocation status), requires the verified `phone_number` claim, and returns the existing app JWT format:

```json
{
  "token": "<Village Seva app JWT>",
  "phoneNumber": "+91...",
  "newAccount": false
}
```

Send the returned `token` as `Authorization: Bearer <token>` for the existing protected APIs. If a valid pre-OTP app token is supplied during the first login, its device record is linked to the Firebase UID so existing posts and requests keep their current owner. Otherwise, a device record is created and subsequent logins with the same Firebase UID reuse it.

### Render Firebase Admin configuration

1. In Firebase Console > Project settings > Service accounts, generate a private-key JSON for the **Village Seva** Firebase project.
2. Base64-encode the entire JSON file locally. For Windows PowerShell:

   ```powershell
   $json = Get-Content .\village-seva-firebase-adminsdk.json -Raw
   $bytes = [System.Text.Encoding]::UTF8.GetBytes($json)
   [Convert]::ToBase64String($bytes) | Set-Clipboard
   ```

3. Add these Render environment variables to the Village Seva backend only:
   - `FIREBASE_AUTH_ENABLED=true`
   - `FIREBASE_PROJECT_ID=<Project ID shown in Firebase Console > Project settings > General>`
   - `FIREBASE_SERVICE_ACCOUNT_JSON_BASE64=<paste the base64 value>`

Keep the service-account key private. Never commit it, put it in Vercel, or expose it in frontend variables. With Firebase auth disabled (the default), the backend continues to start and the endpoint returns 503 until the Render secrets are configured.

The backend retains the existing device JWT authorization model; Firebase verifies the phone identity and is exchanged for that same application token. Once Firebase auth is enabled, silent anonymous device registration is blocked. Recovery codes remain usable only for accounts not yet linked to Firebase, allowing a legacy installation to recover once and then link during OTP login. A Firebase-linked account must use OTP; its old recovery code is rejected.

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
