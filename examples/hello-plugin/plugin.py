from hypogram_sdk import BasePlugin


class Plugin(BasePlugin):
    def on_load(self):
        print("Hello HypoGram plugin loaded")

    def on_unload(self):
        print("Hello HypoGram plugin unloaded")

    def on_event(self, event_name, json_payload):
        if event_name == "app.initialized":
            print("HypoGram initialized: " + str(json_payload))
