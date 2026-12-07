# Google Drive backups

Ivy Loans can back up your loans and loan records to the user's own Google Drive.
The app only requests the `drive.appdata` scope, so it can see the backup file it
created and nothing else from the user's Drive.

## How it works

- Settings exposes a single **Backups** row. It opens a bottom sheet with all
  Google Drive actions (link, automatic backups, back up now, restore, unlink).
- The backup is a JSON file named `ivy-loans-backup.json`, stored in the hidden
  `appDataFolder` of the linked account.
- Only the two most recent previous copies are kept.
- Linking is opt-in. Nothing is uploaded until the user connects an account.
- If a copy exists that this device did not create, the app asks whether to keep
  the local data or restore the Drive copy.

## Google Cloud setup

The app does not embed a client secret or an API key. It uses the Android OAuth
client registered for the application ID and signing certificate. This setup is
done once by the project owner.

1. Open [Google Cloud Console](https://console.cloud.google.com/projectcreate)
   and create or select a project.
2. Enable the [Google Drive API](https://console.cloud.google.com/apis/library/drive.googleapis.com).
3. Open [Google Auth Platform](https://console.cloud.google.com/auth/overview).
   Fill in **Branding** with the app name, a support email and a developer contact.
4. In **Audience**, choose **External** for personal Gmail accounts. While the app
   is in **Testing**, add every test account under **Test users**.
5. In **Data Access**, add only:

   ```
   https://www.googleapis.com/auth/drive.appdata
   ```

6. In [Clients](https://console.cloud.google.com/auth/clients), create one
   **Android** OAuth client per build you distribute:

   | Build | Package name | Signing key |
   | --- | --- | --- |
   | Release | `com.ivy.loans.app` | `sign.jks` (release keystore) |
   | Demo / debug | `com.ivy.loans.app.debug` | `debug.jks` |

   The **SHA-1** must match the certificate that actually signs the APK. The
   current fingerprints are:

   ```
   Release (com.ivy.loans.app)
   08:DA:46:99:70:48:96:DE:53:05:D4:13:0C:2C:6C:59:D2:EE:02:04

   Demo / debug (com.ivy.loans.app.debug)
   96:27:30:45:9B:10:6B:8A:A8:FB:22:54:30:DE:B6:A9:7C:55:96:99
   ```

   The debug key is committed in the repository (`debug.jks`); its signing config
   is in `app/build.gradle.kts`. The release keystore is **not** committed: it is
   stored in CI as the `SIGNING_STORE_BASE64`, `SIGNING_STORE_PASSWORD`,
   `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD` secrets. Keep a secure offline
   backup of `sign.jks` and its password: losing them means no future APK can
   update the installed app.

   To read the fingerprints from a keystore:

   ```bash
   keytool -list -v -keystore sign.jks -alias "$SIGNING_KEY_ALIAS" | grep SHA1
   ```

   The SHA-1 is a public certificate fingerprint, not a secret: Google uses it
   only to verify which signing certificate may use the OAuth client.

7. Re-run the build. No secret needs to be committed: Android OAuth clients are
   verified by package name plus signing certificate.

> The **Internal Release** workflow ships the `release` variant
> (`com.ivy.loans.app`, signed with `sign.jks`), so it uses the release SHA-1
> above. The demo APK built by the **APK** workflow uses
> `com.ivy.loans.app.debug` and the debug SHA-1.

## Troubleshooting

- `Could not link Google Drive` right after tapping the button usually means the
  OAuth client is missing, the package name does not match, or the APK was signed
  with a different certificate than the one registered in Google Cloud.
- On Android 13 and newer the language setting is managed by the system per-app
  locale settings, which is independent from Drive backups.
- If the authorization token is revoked, the Backups sheet shows a
  "needs authorization" state and asks the user to link the account again.
