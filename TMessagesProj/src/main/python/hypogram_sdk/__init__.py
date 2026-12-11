"""Public Python SDK surface for HypoGram plugins."""

SDK_VERSION = "1.0.0"
PLUGIN_API_VERSION = 1


class BasePlugin:
    """Subclass this class and implement optional lifecycle callbacks."""

    def on_load(self):
        pass

    def on_unload(self):
        pass
