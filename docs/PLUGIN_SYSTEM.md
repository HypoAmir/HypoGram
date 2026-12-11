# HypoGram Plugin System

## Runtime baseline

- Android minimum: API 24 (Android 7.0).
- Embedded Python: 3.11 through Chaquopy 17.2.0.
- Chaquopy is applied once to the shared :TMessagesProj Android library, so the Python runtime is packaged into application variants which consume that library.
- Python starts lazily only when an enabled plugin is loaded.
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
  "permissions": []
}
```

The entry-point module must define a class named `Plugin`. It may implement `on_load()`, `on_unload()`, and `on_event(event_name, json_payload)`. The SDK base class is available as `from hypogram_sdk import BasePlugin`.

## Local installation and lifecycle

The Settings page **HypoGram plugins** supports:
- Importing a ZIP from Android's document picker.
- Installing from a direct HTTPS ZIP URL.
- Browsing saved HTTPS plugin catalogs.
- Enabling, disabling, and removing installed plugins.
- Immediate Safe Mode: unload all running plugins while preserving their enabled preferences; turning it off restores them.
- Re-loading enabled plugins after app initialization.

The installer rejects incompatible API versions, unsafe archive paths, oversized archives, invalid IDs, and missing entry points. It stages the extracted files before replacing the installed package. Plugins are installed disabled; enabling is always an explicit action.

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
      "sha256": "REPLACE_WITH_64_HEX_SHA256"
    }
  ]
}
```

For GitHub, host this file in a repository and add its *raw* URL, for example:
`https://raw.githubusercontent.com/OWNER/REPOSITORY/BRANCH/hypogram-plugins.json`.

Catalog downloads are HTTPS-only, redirect-limited, and size-limited. Catalog packages must include a SHA-256 digest which is checked before installation. A hash protects against accidental or in-transit corruption only when the catalog itself is trusted; it is **not** a publisher signature.

For Telegram channels, download the plugin ZIP from the channel and use the document picker, or use a direct HTTPS file link from a post. HypoGram does not scrape private channels or bypass Telegram access controls.

## Security model and compatibility

Python plugins execute inside the HypoGram app process. The permission list is currently descriptive metadata, not an OS-enforced sandbox. A plugin may be able to access any app-process API exposed to Python. Do not install code from untrusted publishers. Direct URL packages are explicitly unverified; repository hashes do not authenticate the publisher.

The current SDK provides lifecycle callbacks, plugin-owned event registration with register_hook/unregister_hook, and a JSON event hook bridge. Events currently include app.initialized, screen.resumed, screen.paused, and chat.screen_opened (screen class only; no chat content or identifiers). It does not yet expose Telegram account/message APIs or an exteraGram compatibility adapter. exteraGram plugins are therefore not guaranteed to run unchanged.

## Implementation status

- [x] Chaquopy 17.2.0 / Python 3.11 runtime.
- [x] Lazy Java-to-Python bridge.
- [x] Plugin manifest validation and bounded ZIP extraction.
- [x] Atomic local installation, enable/disable state, and removal.
- [x] HTTPS catalog support and SHA-256 checked downloads.
- [x] Settings UI for local ZIPs, direct links, repositories, and lifecycle.
- [x] Restore enabled plugins after app initialization.
- [x] Immediate Safe Mode with runtime unload and restore.
- [x] Python lifecycle SDK, plugin-owned hook registration, and JSON event dispatch.
- [ ] Enforced per-plugin permissions and process isolation.
- [ ] Signed publisher/catalog trust roots.
- [ ] Telegram-native channel browser and exteraGram compatibility adapter.
- [ ] More granular Telegram UI hooks.

The manager is an initial executable plugin framework, not a sandbox. Build and runtime verification must pass before treating the feature as production-ready.
