# HypoGram Plugin System

## Runtime baseline

- Android minimum: API 24 (Android 7.0).
- Embedded Python: 3.11 through Chaquopy 17.2.0.
- The Chaquopy plugin is applied once to the shared `:TMessagesProj` Android library. This makes the runtime available to every APK application module without loading multiple Python interpreters.
- Python is initialized lazily through `HypoGramPythonRuntime`; normal app startup does not start Python.

## Plugin package format

A plugin package is a ZIP containing a root-level `hypogram.plugin.json` manifest and a Python entry point. The manifest contract is:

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

IDs must be lowercase ASCII identifiers using letters, digits, underscores, and hyphens. Entry points must remain inside the plugin package. Unknown permissions and incompatible API versions must be rejected by the installer.

## Security model

Plugins are executable code inside the Telegram app process. A permission list is useful for transparency, but it is not an operating-system sandbox: a Python plugin can potentially access app-process APIs if the host exposes them. Never install code from an untrusted source. The production installer must validate archive paths and size limits, stage installs atomically, require explicit user confirmation, and keep plugins disabled until the user enables them.

Unsigned third-party packages must be clearly identified as unverified. A future signed-catalog trust model must use a pinned public key; a hash supplied by the same download source is not a signature.

## Current implementation status

- [x] Chaquopy 17.2.0 dependency and Python 3.11 runtime configuration.
- [x] Lazy Java-to-Python runtime bridge.
- [x] Initial Python SDK base class and API version.
- [ ] ZIP installer, manifest validation, and plugin lifecycle manager.
- [ ] Hook bridge and Telegram UI integration.
- [ ] Repository catalog, GitHub import, and shared-link import.
- [ ] Plugin manager UI, permissions review, safe mode, and compatibility adapter.

The runtime and SDK bootstrap are foundations, not a complete user-facing plugin manager.
