import json
import os
import sys
import tempfile
import unittest
import zipfile

sys.path.insert(0, os.path.abspath("TMessagesProj/src/main/python"))

import hypogram_runtime as runtime


class PluginRuntimeTests(unittest.TestCase):
    def setUp(self):
        runtime._loaded_plugins.clear()
        runtime._hooks.clear()
        runtime._active_plugin_id = None
        self.temp = tempfile.TemporaryDirectory()
        self.root = self.temp.name
        self.entry = os.path.join(self.root, "plugin.py")

    def tearDown(self):
        for plugin_id in list(runtime._loaded_plugins):
            runtime.unload_plugin(plugin_id)
        self.temp.cleanup()

    def test_load_dispatch_and_unload(self):
        with open(self.entry, "w", encoding="utf-8") as file:
            file.write(
                "from hypogram_sdk import BasePlugin, register_hook\n"
                "class Plugin(BasePlugin):\n"
                "    def on_load(self):\n"
                "        self.seen = []\n"
                "        register_hook('app.initialized', self.seen.append)\n"
            )
        self.assertEqual(runtime.load_plugin("sample_plugin", self.root, "plugin.py", ["events.app"]), "loaded")
        runtime.dispatch_event("app.initialized", '{"ready":true}')
        module = runtime._loaded_plugins["sample_plugin"][1]
        self.assertEqual(module.__dict__["Plugin"].__name__, "Plugin")
        instance = runtime._loaded_plugins["sample_plugin"][2]
        self.assertEqual(instance.seen, ['{"ready":true}'])
        self.assertEqual(runtime.unload_plugin("sample_plugin"), "unloaded")
        self.assertNotIn("sample_plugin", runtime._loaded_plugins)
        self.assertNotIn("app.initialized", runtime._hooks)

    def test_legacy_metadata_inspection_does_not_execute_source(self):
        source = (
            '__id__ = "legacy_import"\\n'
            '__name__ = "Legacy Import"\\n'
            '__version__ = "2.0"\\n'
            'raise RuntimeError("must not execute during inspection")\\n'
        )
        manifest = json.loads(runtime.inspect_legacy_plugin(source))
        self.assertEqual(manifest["id"], "legacy_import")
        self.assertEqual(manifest["name"], "Legacy Import")
        self.assertEqual(manifest["entrypoint"], "plugin.py")

    def test_exteragram_base_plugin_lifecycle_adapter(self):
        with open(self.entry, "w", encoding="utf-8") as file:
            file.write(
                "from base_plugin import BasePlugin\n"
                "class LegacyStylePlugin(BasePlugin):\n"
                "    def on_plugin_load(self):\n"
                "        self.loaded = True\n"
            )
        self.assertEqual(runtime.load_plugin("legacy_plugin", self.root, "plugin.py", []), "loaded")
        instance = runtime._loaded_plugins["legacy_plugin"][2]
        self.assertTrue(instance.loaded)

    def test_hook_requires_explicit_capability(self):
        with open(self.entry, "w", encoding="utf-8") as file:
            file.write(
                "from hypogram_sdk import BasePlugin, register_hook\n"
                "class Plugin(BasePlugin):\n"
                "    def on_load(self):\n"
                "        register_hook('app.initialized', lambda payload: None)\n"
            )
        with self.assertRaises(PermissionError):
            runtime.load_plugin("denied_plugin", self.root, "plugin.py", [])

    def test_load_plugin_from_archive_descriptor_path(self):
        archive = os.path.join(self.root, "package.zip")
        with zipfile.ZipFile(archive, "w") as package:
            package.writestr("plugin.py",
                "from hypogram_sdk import BasePlugin\n"
                "class Plugin(BasePlugin):\n"
                "    def on_load(self):\n"
                "        self.loaded = True\n")
        self.assertEqual(runtime.load_plugin_archive("zip_plugin", archive, "plugin.py", []), "loaded")
        self.assertTrue(runtime._loaded_plugins["zip_plugin"][2].loaded)

    def test_rejects_path_escape(self):
        with self.assertRaises(ValueError):
            runtime.load_plugin("sample_plugin", self.root, "../outside.py")

    def test_load_failure_cleans_module(self):
        with open(self.entry, "w", encoding="utf-8") as file:
            file.write("raise RuntimeError('broken plugin')\n")
        with self.assertRaises(RuntimeError):
            runtime.load_plugin("broken_plugin", self.root, "plugin.py", ["events.app"])
        self.assertNotIn("_hypogram_plugin_broken_plugin", sys.modules)
        self.assertNotIn(self.root, sys.path)


if __name__ == "__main__":
    unittest.main()
