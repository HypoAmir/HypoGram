# HPGram — Android Fork Roadmap

HPGram is an unofficial Android client fork based on the Telegram Android source tree.

## Product direction

- Product name: **HPGram**
- First target: Android APK
- Messaging foundation: Telegram's existing MTProto client and Telegram account infrastructure
- UI direction: a multi-theme system in which themes may define distinct layouts, navigation, chat-list presentation, message bubbles, profile/settings screens, typography, icons, motion, and colors.
- Initial theme concepts: Liquid Glass, Minimal Dark, Cyberpunk, Royal, Pure Light, and Aurora.
- The theme architecture must allow additional themes later without rewriting messaging or storage layers.

## Architecture principles

1. Keep protocol, account, chat, media, and local-storage behavior separate from presentation.
2. Introduce a theme/presentation layer incrementally; avoid a risky wholesale rewrite of Telegram UI.
3. Preserve upstream functionality and make changes in small, reviewable commits.
4. Keep HPGram branding and application identifiers distinct from Telegram's official app.
5. Never commit API credentials, Firebase configuration, signing keys, or passwords. Supply developer-local configuration through documented ignored files or CI secrets.
6. Before publishing builds, obtain an HPGram-specific Telegram API ID/hash and configure Firebase and signing credentials as required.
7. Respect the upstream licenses and publish the corresponding source for distributed modified builds. Keep required notices and attribution.

## Development phases

### Phase 0 — Repository and build baseline
- Verify upstream origin, submodules, build instructions, and current Gradle/Android toolchain.
- Create an isolated development branch.
- Establish a reproducible debug build before UI changes.

### Phase 1 — HPGram identity
- Set app display name and launcher assets.
- Define a distinct application ID/package strategy so HPGram can coexist with Telegram.
- Add a dedicated About/credits screen and preserve required notices.

### Phase 2 — Theme foundation
- Define theme tokens and a theme registry.
- Add persistent theme selection and safe fallback behavior.
- Keep theme switching independent of chat/account state.

### Phase 3 — First three themes
- Implement Liquid Glass, Minimal Dark, and Pure Light as the first quality baseline.
- Validate accessibility, performance, reduced-motion behavior, and low-end device fallback.

### Phase 4 — Distinct layouts and remaining themes
- Add Cyberpunk, Royal, and Aurora.
- Permit themes to supply distinct screen layouts and navigation patterns while sharing domain logic.

### Phase 5 — Build and release
- Add CI debug builds, automated checks, versioning, and release documentation.
- Test installation, upgrades, notifications, media, calls, and account login on physical devices.

## Current status

Repository bootstrap is in progress. The `hpgram/development` branch contains the roadmap, HPGram display-name strings, local-only Telegram API credential wiring, and a guide for local Firebase/signing configuration. Upstream Telegram API credentials and upstream-only SafetyNet, Google OAuth, Huawei store, passkey, and FPNV settings have been cleared/disabled in `BuildVars`. The base Android application ID is now `com.hypoamir.hpgram`; debug and standalone variants append their existing suffixes. The identifier change has not yet been validated by a local Android build. No APK has been built and no theme UI has been implemented yet.
