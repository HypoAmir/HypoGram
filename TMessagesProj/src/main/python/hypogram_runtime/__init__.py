"""HypoGram embedded runtime, lifecycle, and event hooks."""

import importlib.util
import os
import re
import sys

RUNTIME_VERSION = "1.0.0"
PLUGIN_API_VERSION = 1
_loaded_plugins = {}
_hooks = {}
_active_plugin_id = None
_active_permissions = set()
_EVENT_PATTERN = re.compile(r"^[a-z][a-z0-9_.-]{0,63}$")


def runtime_info():
    return "HypoGram Python runtime " + RUNTIME_VERSION + " (Plugin API " + str(PLUGIN_API_VERSION) + ")"


def _required_permission(event_name):
    if event_name in ('app.initialized', 'plugins.restored'):
        return 'events.app'
    if event_name.startswith('screen.'):
        return 'events.screen'
    if event_name.startswith('chat.'):
        return 'events.chat'
    return 'events.custom'


def register_hook(event_name, callback):
    if _active_plugin_id is None:
        raise RuntimeError("Hooks may only be registered while a plugin lifecycle callback is running")
    if not isinstance(event_name, str) or not _EVENT_PATTERN.match(event_name):
        raise ValueError("Invalid HypoGram event name")
    required = _required_permission(event_name)
    if required not in _active_permissions:
        raise PermissionError("Plugin has not been granted: " + required)
    if not callable(callback):
        raise TypeError("Hook callback must be callable")
    _hooks.setdefault(event_name, []).append((_active_plugin_id, callback))


def unregister_hook(event_name, callback):
    if _active_plugin_id is None:
        raise RuntimeError("Hooks may only be unregistered by an active plugin")
    callbacks = _hooks.get(event_name, [])
    _hooks[event_name] = [
        item for item in callbacks
        if not (item[0] == _active_plugin_id and item[1] is callback)
    ]
    if not _hooks[event_name]:
        _hooks.pop(event_name, None)


def load_plugin(plugin_id, plugin_directory, entrypoint, granted_permissions=None):
    global _active_plugin_id, _active_permissions
    if plugin_id in _loaded_plugins:
        return "already_loaded"
    root = os.path.realpath(plugin_directory)
    path = os.path.realpath(os.path.join(root, entrypoint))
    if not path.startswith(root + os.sep) or not path.endswith(".py") or not os.path.isfile(path):
        raise ValueError("Invalid plugin entry point")
    if root not in sys.path:
        sys.path.insert(0, root)
    module_name = "_hypogram_plugin_" + plugin_id.replace("-", "_")
    spec = importlib.util.spec_from_file_location(module_name, path)
    if spec is None or spec.loader is None:
        raise ImportError("Unable to load plugin module")
    module = importlib.util.module_from_spec(spec)
    sys.modules[module_name] = module
    try:
        _active_plugin_id = plugin_id
        _active_permissions = set(granted_permissions or [])
        spec.loader.exec_module(module)
        plugin_class = getattr(module, "Plugin", None)
        if plugin_class is None:
            try:
                from base_plugin import BasePlugin
                for candidate in module.__dict__.values():
                    if isinstance(candidate, type) and candidate is not BasePlugin:
                        try:
                            if issubclass(candidate, BasePlugin):
                                plugin_class = candidate
                                break
                        except TypeError:
                            pass
            except ImportError:
                pass
        if plugin_class is None:
            raise TypeError("Plugin entry point must define Plugin or a BasePlugin subclass")
        instance = plugin_class()
        callback = getattr(instance, "on_load", None)
        if callable(callback):
            callback()
        _loaded_plugins[plugin_id] = (module_name, module, instance, root, set(_active_permissions))
        return "loaded"
    except Exception:
        _hooks_cleanup(plugin_id)
        sys.modules.pop(module_name, None)
        if root in sys.path:
            sys.path.remove(root)
        raise
    finally:
        _active_plugin_id = None
        _active_permissions = set()


def _hooks_cleanup(plugin_id):
    for event_name in list(_hooks):
        _hooks[event_name] = [item for item in _hooks[event_name] if item[0] != plugin_id]
        if not _hooks[event_name]:
            _hooks.pop(event_name, None)


def unload_plugin(plugin_id):
    global _active_plugin_id
    loaded = _loaded_plugins.pop(plugin_id, None)
    if loaded is None:
        return "not_loaded"
    module_name, module, instance, root, _ = loaded
    try:
        _active_plugin_id = plugin_id
        callback = getattr(instance, "on_unload", None)
        if callable(callback):
            callback()
    except Exception as error:
        # Cleanup still completes even when a plugin's shutdown callback fails.
        print("HypoGram plugin unload error for " + plugin_id + ": " + str(error))
    finally:
        _active_plugin_id = None
        _hooks_cleanup(plugin_id)
        sys.modules.pop(module_name, None)
        if root in sys.path:
            sys.path.remove(root)
    return "unloaded"


def dispatch_event(event_name, payload):
    """Send an event to enabled plugin instances; callback errors stay isolated."""
    errors = []
    for plugin_id, (_, _, instance, _, permissions) in list(_loaded_plugins.items()):
        if _required_permission(event_name) not in permissions:
            continue
        callback = getattr(instance, "on_event", None)
        if callable(callback):
            try:
                callback(event_name, payload)
            except Exception as error:
                errors.append(plugin_id + ": " + str(error))
    for plugin_id, callback in list(_hooks.get(event_name, [])):
        if plugin_id not in _loaded_plugins:
            continue
        try:
            callback(payload)
        except Exception as error:
            errors.append(plugin_id + ": " + str(error))
    return errors
