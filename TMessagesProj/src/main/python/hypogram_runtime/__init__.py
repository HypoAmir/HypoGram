"""HypoGram embedded runtime and plugin lifecycle."""

import importlib.util
import os
import sys

RUNTIME_VERSION = "1.0.0"
PLUGIN_API_VERSION = 1
_loaded_plugins = {}


def runtime_info():
    return "HypoGram Python runtime " + RUNTIME_VERSION + " (Plugin API " + str(PLUGIN_API_VERSION) + ")"


def load_plugin(plugin_id, plugin_directory, entrypoint):
    if plugin_id in _loaded_plugins:
        return "already_loaded"
    root = os.path.realpath(plugin_directory)
    path = os.path.realpath(os.path.join(root, entrypoint))
    if not path.startswith(root + os.sep) or not path.endswith(".py") or not os.path.isfile(path):
        raise ValueError("Invalid plugin entry point")
    module_name = "_hypogram_plugin_" + plugin_id.replace("-", "_")
    spec = importlib.util.spec_from_file_location(module_name, path)
    if spec is None or spec.loader is None:
        raise ImportError("Unable to load plugin module")
    module = importlib.util.module_from_spec(spec)
    sys.modules[module_name] = module
    try:
        spec.loader.exec_module(module)
        plugin_class = getattr(module, "Plugin", None)
        if plugin_class is None:
            raise TypeError("Plugin entry point must define a Plugin class")
        instance = plugin_class()
        callback = getattr(instance, "on_load", None)
        if callable(callback):
            callback()
        _loaded_plugins[plugin_id] = (module_name, module, instance)
        return "loaded"
    except Exception:
        sys.modules.pop(module_name, None)
        raise


def unload_plugin(plugin_id):
    loaded = _loaded_plugins.pop(plugin_id, None)
    if loaded is None:
        return "not_loaded"
    module_name, module, instance = loaded
    callback = getattr(instance, "on_unload", None)
    if callable(callback):
        callback()
    sys.modules.pop(module_name, None)
    return "unloaded"
