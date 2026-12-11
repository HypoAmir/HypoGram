from hypogram_sdk import BasePlugin, register_hook


class Plugin(BasePlugin):
    def on_load(self):
        register_hook("app.initialized", self.on_app_initialized)

    def on_app_initialized(self, json_payload):
        print("Hello HypoGram! App initialized: " + str(json_payload))

    def on_unload(self):
        print("Hello HypoGram plugin unloaded")
