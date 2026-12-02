# LifeTrack

Local lifestyle tracker for Android, built with Kotlin Multiplatform and Compose Multiplatform. Android is the active target; adding iOS is deferred until explicitly approved.

## Architecture

| Module / source set | Responsibility |
| --- | --- |
| `shared/src/commonMain` | Domain models, repository contracts, report calculations, CounterViewModel, shared screens, design system, navigation shell and feedback |
| `shared/src/androidMain` | Android implementations of shared platform services, including clock and report calendar |
| `app/src/main` | Android entry point, native navigation, SQLite repositories, biometric authentication, lifecycle, native pickers, image resources and platform adapters |
| `shared/src/androidUnitTest` | Shared logic JVM tests |
| `app/src/test` | JUnit and Robolectric repository, SQLite and precision regression tests |

Platform services are injected into shared code through interfaces and callbacks. Weight entry uses a protected dialog; weight history is integrated into the authenticated general history table, and weight trends are protected within the trends screen. Exact decimal conversion is supplied by the Android adapter. Data remains local in `lifetrack.db`; weights are stored as integer grams. Preserve existing data through explicit schema migrations.

## Build and tests

The regular APK workflow runs `gradle --no-daemon :shared:testDebugUnitTest` before assembling the APK. Failed shared tests block publication. The separate manual **Full regression tests** workflow runs `gradle --no-daemon :shared:testDebugUnitTest :app:testDebugUnitTest` on explicit approval, particularly after database changes and before official releases. It does not publish an APK. Device UI, accessibility and biometric behavior require separate device verification.

Build only after explicit approval, using workflow_dispatch or an approved update to `.github/build-request.txt`. The APK is published as `LifeTrack.apk`. Permanent signing uses the existing `ANDROID_KEYSTORE_BASE64` repository secret.

Application ID: `com.shabydevelop.lifetrack`. Preserve this ID and signing certificate for in-place updates.

## Google Play bundle

The manual **Build Google Play Release** workflow builds a release AAB, runs shared tests and verifies the upload certificate before publishing the `LifeTrack-Play-bundle` Actions artifact (not a GitHub APK release). Run only after explicit approval. Supply a unique positive Play version code greater than previous Play uploads; coordinate with APK version codes if using the same device.

Create and securely back up a dedicated upload key. Configure repository Actions secrets: `PLAY_UPLOAD_KEYSTORE_BASE64`, `PLAY_UPLOAD_STORE_PASSWORD`, `PLAY_UPLOAD_KEY_ALIAS`, `PLAY_UPLOAD_KEY_PASSWORD`. Never commit keys or passwords. Google Play App Signing is separate from the existing permanent debug APK signing; Play-installed builds may not update sideloaded APKs in place. Back up local data before switching installation channels. Release bundles are not debuggable, so the ADB run-as load-test tool is for debug APKs only. Verify Play requirements and device behavior before publication.

## Wireless Android updates (Windows PowerShell)

ADB is installed at `C:\platform-tools\adb.exe`. Enable Wireless debugging and connect both devices to the same Wi-Fi network.

Initial pairing (only if not already paired; use the pairing IP and port displayed on the phone):

```powershell
& "C:\platform-tools\adb.exe" pair IP:PORT
```

If installation reports `adb.exe: no devices/emulators found`, first turn Wireless debugging off and back on on the phone, then verify the connection with `adb devices`. This may restore an already paired device without re-pairing.

For an already paired device, discover the current connection endpoint if automatic connection is unavailable:

```powershell
& "C:\platform-tools\adb.exe" mdns services
```

Connect using the IP and port of `_adb-tls-connect._tcp`, not the pairing port:

```powershell
& "C:\platform-tools\adb.exe" connect IP:PORT
```

Verify the connection:

```powershell
& "C:\platform-tools\adb.exe" devices
```

Download the latest published APK to TEMP, install in place and delete the temporary file only after successful installation. Run after confirming the requested release has been published:

```powershell
$p = "$env:TEMP\LifeTrack.apk"; Invoke-WebRequest -Uri "https://github.com/shabydevelop-code/LifeTrack/releases/latest/download/LifeTrack.apk" -OutFile $p -ErrorAction Stop; & "C:\platform-tools\adb.exe" install -r $p; if ($LASTEXITCODE -eq 0) { Remove-Item $p }
```

Development rules: [AGENTS.md](AGENTS.md).

## External database load test (Windows PowerShell)

No local repository checkout or APK rebuild is required. Requires Python 3 and one connected Wireless ADB device. If ADB reports no devices, restart Wireless debugging on the phone and verify the connection.

Download or update the standalone tool in the existing local working directory:

```powershell
New-Item -ItemType Directory -Force "C:\yossi\ChatGpt\LifeTrack" | Out-Null; Invoke-WebRequest -Uri "https://raw.githubusercontent.com/shabydevelop-code/LifeTrack/main/scripts/load_test.py" -OutFile "C:\yossi\ChatGpt\LifeTrack\load_test.py" -ErrorAction Stop
```

Start a test session with 10,000 synthetic events and 365 weight entries spread over one year:

```powershell
python C:\yossi\ChatGpt\LifeTrack\load_test.py START --count 10000 --days 365
```

START stops the app, saves the original database under `%USERPROFILE%\LifeTrack-load-test`, checks SQLite integrity, creates a test copy containing original and synthetic data, and installs the copy with SHA-256 verification. Nonempty SQLite journal/WAL blocks START. Keep the backup private and do not delete or overwrite it. If START reports Upload verification failed, update the script as above and use RETRY rather than START:

```powershell
python C:\yossi\ChatGpt\LifeTrack\load_test.py RETRY
```

RETRY verifies the device, backup hash and unchanged original database before installing the existing test copy. Binary transfer uses ADB push, followed by hash verification. If RETRY is not recognized, the local script is outdated. Do not bypass a verification failure.

After successful installation, open the app and test startup, daily/weekly/monthly/total trends, history pagination, filters and editing, weight history and protected weight trends. Do not enter real reports during the test; all test-session changes will be discarded.

Restore the original database:

```powershell
python C:\yossi\ChatGpt\LifeTrack\load_test.py RESTORE
```

RESTORE verifies the backup and device, stops the app, reinstalls the original database and checks its SHA-256 hash. Reopen the app and verify the original reports and weights. Retain the backup until restoration is verified. After successful RESTORE, the next START automatically rotates the inactive backup only after preparing and verifying the new snapshot. Active backups block START; never remove them. If installation fails, the previous backup is retained as well. Do not commit databases or backups to Git.
