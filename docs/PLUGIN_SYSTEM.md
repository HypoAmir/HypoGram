# HypoGram Plugin System

## Runtime baseline

- Android minimum: API 24 (Android 7.0).
- Embedded Python: 3.11 through Chaquopy 17.2.0.
- Chaquopy is applied once to the shared :TMessagesProj Android library, so the Python runtime is packaged into application variants which consume that library.
- Plugin Python executes in a dedicated Android service process separate from the Telegram UI process. It shares the app UID and Android permissions because Chaquopy needs the app's private runtime storage. Plugin archives are passed over Binder as file descriptors, and Telegram client initialization is skipped in the runner process. This protects the UI process from many plugin crashes and blocking callbacks, but it is not an OS security sandbox.
- Python starts lazily inside the plugin runner service when an enabled plugin is loaded.
- Enabled plugins are restored on the app's initialization queue. A broken plugin is logged and skipped so it cannot block the rest of Telegram startup.

## Package format

A plugin is a ZIP containing a root-level manifest and Python entry point:

```text
example-plugin.zip
├── hypogram.plugin.json
├── plugin.py
└── helpers.py
```

Manifest:

```json
{
  "id": "example_plugin",
  "name": "Example Plugin",
  "version": "1.0.0",
  "api_version": 1,
  "entrypoint": "plugin.py",
  "permissions": ["events.app"]
}
```

The entry-point module must define a class named `Plugin` (or an exteraGram-style subclass of `base_plugin.BasePlugin`). It may implement `on_load()`, `on_unload()`, and `on_event(event_name, json_payload)`. The SDK base class is available as `from hypogram_sdk import BasePlugin`. The `permissions` array is a request list; the user grants each capability on enable. Supported values are `events.app`, `events.screen`, `events.chat`, and `events.custom`. A plugin cannot register or receive the corresponding event hooks unless the user granted that capability.

## Local installation and lifecycle

The Settings page **HypoGram plugins** supports:
- Importing a ZIP or a single-file exteraGram-style `.py` plugin from Android's document picker.
- Sharing a plugin file from Telegram or another app to the **HypoGram plugin importer**.
- Installing from a direct HTTPS ZIP URL.
- Browsing saved HTTPS plugin catalogs.
- Enabling, disabling, and removing installed plugins.
- Immediate Safe Mode: unload all running plugins while preserving their enabled preferences; turning it off restores them.
- Re-loading enabled plugins after app initialization.

The installer rejects incompatible API versions, unsafe archive paths, oversized archives, invalid IDs, unknown permissions, and missing entry points. Only root-level Python entry points are currently accepted. It stages the extracted files before replacing the installed package. Plugins are installed disabled; enabling is always an explicit action.

## Repository catalog

A repository is an HTTPS URL returning JSON:

```json
{
  "schema_version": 1,
  "plugins": [
    {
      "id": "example_plugin",
      "name": "Example Plugin",
      "version": "1.0.0",
      "api_version": 1,
      "download_url": "https://example.org/example-plugin-1.0.0.zip",
      "sha256": "REPLACE_WITH_64_HEX_SHA256",
      "signature": "BASE64_RSA_SHA256_SIGNATURE_OF_THE_EXACT_ZIP_BYTES"
    }
  ]
}
```

To sign a package and obtain the exact catalog fields plus the publisher key, run `bash tools/sign-hypogram-plugin.sh plugin.zip publisher-private-rsa.pem`. Keep the private key offline; only publish the returned Base64 X.509 public key and per-package signature. The script requires OpenSSL and `sha256sum`.

For GitHub, host this file in a repository and add its *raw* URL, for example:
`https://raw.githubusercontent.com/OWNER/REPOSITORY/BRANCH/hypogram-plugins.json`.

Catalog downloads are HTTPS-only, redirect-limited, and size-limited. Each entry must include a SHA-256 digest and a Base64 RSA/SHA-256 signature over the exact ZIP bytes. When adding a repository, the user pins the publisher RSA public key (X.509 DER encoded as Base64). HypoGram verifies the signature against that pinned key and displays its SHA-256 fingerprint. Users must compare the fingerprint with the publisher through an independent channel. The key is pinned per repository URL; changing it requires removing and adding the repository again.

For Telegram channels, use Telegram's Share action on a plugin ZIP or `.py` file and choose HypoGram plugin importer, or download the file and select it in the document picker. HypoGram does not scrape private channels, fetch channel history, or bypass Telegram access controls.

## Security model and compatibility

Python plugins execute in a dedicated service process separate from Telegram's UI process. The runner shares the app UID and Android permissions so Chaquopy can use its packaged runtime and private storage; therefore it is not an OS security sandbox and arbitrary plugin code must be trusted. It does protect the UI process from many plugin crashes and blocking callbacks. Plugin code is transferred through a read-only file descriptor. The SDK enforces user-granted event capabilities (`events.app`, `events.screen`, `events.chat`, and `events.custom`) before hook registration and dispatch. Local ZIP/`.py` imports and direct HTTPS ZIP links are unsigned and should be treated as untrusted code.

The HypoGram SDK provides lifecycle callbacks, plugin-owned event registration with register_hook/unregister_hook, and a JSON event hook bridge. Events currently include `app.initialized`, `screen.resumed`, `screen.paused`, and `chat.screen_opened` (screen class only; no chat content or identifiers). The limited exteraGram import adapter supports `base_plugin.BasePlugin`, `HookResult`, `HookStrategy`, basic literal metadata, and data-only `ui.settings` descriptors. Single-file `.py` plugins with `__id__` and `__name__` can be imported directly; the importer reads metadata using Python AST literal parsing without executing the source during inspection. Legacy `on_plugin_load` / `on_plugin_unload` lifecycle names are mapped. Xposed/reflection hooks, request interception, outgoing-message hooks, Telegram client controllers, Android UI actions, and plugin settings persistence are deliberately unavailable and raise explicit errors. Many exteraGram plugins therefore will not run unchanged; this adapter is a compatibility starting point, not full API parity.

## Implementation status

- [x] Chaquopy 17.2.0 / Python 3.11 runtime.
- [x] Lazy Java-to-Python bridge.
- [x] Plugin manifest validation and bounded ZIP extraction.
- [x] Atomic local installation, enable/disable state, and removal.
- [x] HTTPS catalog support and SHA-256 checked downloads.
- [x] Settings UI for local ZIPs, direct links, repositories, and lifecycle.
- [x] Restore enabled plugins after app initialization.
- [x] Immediate Safe Mode with runtime unload and restore.
- [x] Dedicated plugin runner process via Binder and read-only package file descriptors (same app UID; not an OS security sandbox).
- [x] User-granted event capabilities enforced by the Python SDK.
- [x] RSA publisher signatures with per-repository pinned public keys.
- [x] exteraGram lifecycle/import compatibility layer with explicit unsupported API errors.
- [x] Telegram share-to-HypoGram plugin file import.
- [x] Python lifecycle SDK, plugin-owned hook registration, and JSON event dispatch.
- [ ] Full exteraGram Xposed/request/message/UI API compatibility.
- [ ] Telegram-native in-app channel browser (share/import is supported).
- [ ] Formal security audit of the plugin runner process and capability model.
- [ ] More granular Telegram UI hooks.

The manager is an initial executable plugin framework, not a sandbox. Build and runtime verification must pass before treating the feature as production-ready.
