# HPGram local development configuration

This fork must use its own Telegram API application credentials. Do not copy credentials from the upstream Telegram client or commit secrets to Git.

## Telegram API credentials

1. Obtain an API ID and API hash for your own application from Telegram's developer portal.
2. Open the repository-root `local.properties` file (it is ignored by Git).
3. Add:

```properties
HPGRAM_API_ID=your_numeric_api_id
HPGRAM_API_HASH=your_api_hash
```

The Android module exposes these as `BuildConfig.HPGRAM_API_ID` and `BuildConfig.HPGRAM_API_HASH`. Empty defaults are used if they are absent; API-dependent functionality will not be ready until valid values are supplied.

## Android application ID

The current application ID is `com.hypoamir.hpgram`. Debug builds append `.beta`; standalone builds append `.web`. Register Firebase/OAuth clients against the exact application ID and signing certificate used by each build variant.

## Firebase and signing

Place project-specific `google-services.json` where the Android Gradle plugin expects it. It is ignored by Git. Keep private signing keys and passwords outside source control; use encrypted repository secrets for CI.

## Before publishing

- Confirm the final HPGram package/application ID.
- Configure matching Firebase Android app registration and OAuth clients.
- Verify no upstream Telegram app credentials or store identifiers remain in the release build.
- Follow the upstream GPL-2.0-or-later license and source-distribution obligations.
