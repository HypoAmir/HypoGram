"""Public Python SDK surface for HypoGram plugins."""

from hypogram_runtime import register_hook, unregister_hook

SDK_VERSION = "1.0.0"
PLUGIN_API_VERSION = 1


class BasePlugin:
    """Subclass this class and implement optional lifecycle callbacks."""

    def on_load(self):
        pass

    def on_unload(self):
        pass

    def on_event(self, event_name, json_payload):
        pass


__all__ = [
    "BasePlugin",
    "PLUGIN_API_VERSION",
    "SDK_VERSION",
    "register_hook",
    "unregister_hook",
]
