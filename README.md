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

Platform services are injected into shared code through interfaces and callbacks. Weight screen state is currently managed within the shared composable; exact decimal conversion is supplied by the Android adapter. Data remains local in `eattrack.db`; weights are stored as integer grams. Preserve existing data through explicit schema migrations.

## Build and tests

The regular APK workflow runs `gradle --no-daemon :shared:testDebugUnitTest` before assembling the APK. Failed shared tests block publication. The separate manual **Full regression tests** workflow runs `gradle --no-daemon :shared:testDebugUnitTest :app:testDebugUnitTest` on explicit approval, particularly after database changes and before official releases. It does not publish an APK. Device UI, accessibility and biometric behavior require separate device verification.

Build only after explicit approval, using workflow_dispatch or an approved update to `.github/build-request.txt`. The APK is published as `LifeTrack.apk`. Permanent signing uses the existing `ANDROID_KEYSTORE_BASE64` repository secret.

Application ID: `com.shabydevelop.eattrack`. Preserve this ID and signing certificate for in-place updates.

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

## External database load test

Requires Python 3 and a single connected Wireless ADB device. Run from repository root. START creates a verified original backup in the user home directory, adds synthetic records to a copy and installs that copy. RESTORE reinstalls the verified original. Do not enter real reports during testing; all test-session changes are discarded. Nonempty SQLite journal/WAL blocks START. Keep the backup private and retain it until restoration is verified. After successful RESTORE, move the backup directory outside the repository before another START.

```powershell
python scripts/load_test.py START --count 10000 --days 365
```

```powershell
python scripts/load_test.py RESTORE
```
