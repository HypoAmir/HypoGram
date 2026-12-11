"""Public Python SDK surface for HypoGram plugins.

Plugin modules should import from hypogram_sdk rather than internal app modules.
The API is intentionally small until the Java hook and UI bridges are available.
"""

SDK_VERSION = "1.0.0"
PLUGIN_API_VERSION = 1


class BasePlugin:
    """Base class for a HypoGram plugin.

    Subclasses may implement on_load() and on_unload(). These callbacks are
    invoked by the plugin host; importing a plugin does not enable it.
    """

    def on_load(self):
        pass

    def on_unload(self):
        pass
