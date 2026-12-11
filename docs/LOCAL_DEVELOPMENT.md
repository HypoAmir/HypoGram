# HypoGram local development configuration

This fork must use its own Telegram API application credentials. Do not copy credentials from the upstream Telegram client or commit secrets to Git.

## Telegram API credentials

1. Obtain an API ID and API hash for your own application from Telegram's developer portal.
2. Open the repository-root `local.properties` file (it is ignored by Git).
3. Add:

```properties
HYPOGRAM_API_ID=your_numeric_api_id
HYPOGRAM_API_HASH=your_api_hash
```

The Android module exposes these as `BuildConfig.HYPOGRAM_API_ID` and `BuildConfig.HYPOGRAM_API_HASH`. Empty defaults are used if they are absent; API-dependent functionality will not be ready until valid values are supplied.

## Android application ID

The current application ID is `com.hypoamir.hypogram`. Debug builds append `.beta`; standalone builds append `.web`. Register Firebase/OAuth clients against the exact application ID and signing certificate used by each build variant.

## Firebase and signing

Firebase processing is skipped when no project-specific `google-services.json` is present, so a compile-only debug build can be prepared before Firebase setup. For push notifications and other Firebase-backed features, register the exact HypoGram application IDs and add your own `google-services.json` to `TMessagesProj_App/` for the HypoGram application module. The file is ignored by Git; never reuse the upstream Telegram Firebase configuration.

The repository's GitHub Actions workflow is manual (`workflow_dispatch`). Before running it, add these repository Actions secrets under **Settings → Secrets and variables → Actions**:

- `HYPOGRAM_API_ID`
- `HYPOGRAM_API_HASH`

Then open **Actions → HypoGram Android debug build → Run workflow**. The workflow checks that both secrets exist, checks out submodules, installs the pinned Android SDK/NDK/CMake versions, and uploads the debug APK as an artifact. Do not paste the API hash into source files, commits, or chat.

## Before publishing

- Confirm the final HypoGram package/application ID.
- Configure matching Firebase Android app registration and OAuth clients.
- Verify no upstream Telegram app credentials or store identifiers remain in the release build.
- Follow the upstream GPL-2.0-or-later license and source-distribution obligations.
