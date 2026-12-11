# HypoGram for Android

HypoGram is an unofficial Android client fork based on the Telegram for Android open-source codebase. It is an independent community project and is not the official Telegram application or affiliated with Telegram.

- Android application ID: `com.hypoamir.hypogram`
- Active development branch: `hypogram/development`
- Messaging foundation: Telegram's MTProto client and account infrastructure
- Current status: repository bootstrap and build preparation; no verified APK or completed custom theme UI yet.

## Project documentation

- [Development roadmap](docs/HYPOGRAM_ROADMAP.md)
- [Theme-system architecture](docs/THEME_SYSTEM.md)
- [Local development and CI setup](docs/LOCAL_DEVELOPMENT.md)

## Build requirements

Use Android Studio 2025.1.4 or compatible tooling, JDK 17, Android SDK 36, Android NDK 27.2.12479018, and CMake 3.22.1. Clone the repository with its submodules:

```bash
git clone --recursive https://github.com/HypoAmir/HypoGram.git
cd HypoGram
```

Create a root `local.properties` file (it is ignored by Git) containing:

```properties
sdk.dir=/absolute/path/to/your/Android/Sdk
HYPOGRAM_API_ID=your_numeric_api_id
HYPOGRAM_API_HASH=your_api_hash
```

Obtain your own Telegram API ID and hash from [Telegram's developer portal](https://my.telegram.org). Do not use upstream Telegram client credentials. Then build the debug APK:

```bash
./gradlew :TMessagesProj_App:assembleAfatDebug
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

## GitHub Actions build

The repository includes a manual **HypoGram Android debug build** workflow. Add repository Actions secrets named `HYPOGRAM_API_ID` and `HYPOGRAM_API_HASH`, then run it from the Actions tab. It checks out submodules, installs the Android toolchain, builds the debug variant, and uploads the APK artifact. See [CI setup instructions](docs/LOCAL_DEVELOPMENT.md).

Firebase is optional for compile-only development. Push notifications and other Firebase-backed functionality require an HypoGram-specific Firebase Android app configuration for the exact application ID and signing certificate. Never commit `google-services.json`, private signing keys, or passwords.

## Upstream project, attribution, and license

HypoGram retains the upstream Telegram Android source code and its applicable license notices. Review the repository license and upstream notices before modifying or redistributing the project. If you distribute modified binaries, comply with the applicable GPL source-distribution and attribution obligations. Do not use Telegram's official name or logo in a way that implies this is the official Telegram application.

Telegram API and protocol documentation: https://core.telegram.org/api
