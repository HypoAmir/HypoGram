"""Limited exteraGram import compatibility for the supported HypoGram SDK surface."""
from hypogram_sdk import BasePlugin as _HypoBasePlugin


class PluginError(RuntimeError):
    pass


class HookStrategy:
    DEFAULT = "default"
    CANCEL = "cancel"
    MODIFY = "modify"
    MODIFY_FINAL = "modify_final"


class HookResult:
    def __init__(self, strategy=HookStrategy.DEFAULT, request=None, response=None,
                 update=None, updates=None, params=None):
        self.strategy = strategy
        self.request = request
        self.response = response
        self.update = update
        self.updates = updates
        self.params = params


class BasePlugin(_HypoBasePlugin):
    def on_load(self):
        callback = getattr(self, "on_plugin_load", None)
        if callable(callback):
            callback()

    def on_unload(self):
        callback = getattr(self, "on_plugin_unload", None)
        if callable(callback):
            callback()

    def add_hook(self, name, match_substring=False, priority=0):
        raise PluginError("Low-level exteraGram/Xposed request hooks are not implemented: " + str(name))

    def add_on_send_message_hook(self, priority=0):
        raise PluginError("Outgoing-message interception is not available in HypoGram yet")

    def client(self, account=None):
        raise PluginError("Telegram client controller APIs are not exposed by HypoGram")

    def get_setting(self, key, default=None):
        return default

    def set_setting(self, key, value):
        raise PluginError("Plugin settings persistence is not implemented yet")

    @property
    def logger(self):
        import logging
        return logging.getLogger("HypoGramPlugin")
