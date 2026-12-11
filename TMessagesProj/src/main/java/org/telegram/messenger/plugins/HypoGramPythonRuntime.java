package org.telegram.messenger.plugins;

import android.content.Context;

import com.chaquo.python.AndroidPlatform;
import com.chaquo.python.PyObject;
import com.chaquo.python.Python;

public final class HypoGramPythonRuntime {

    private static volatile boolean initialized;

    private HypoGramPythonRuntime() {
    }

    public static synchronized void start(Context context) {
        if (initialized || Python.isStarted()) {
            initialized = true;
            return;
        }
        if (context == null) {
            throw new IllegalArgumentException("A context is required to start Python");
        }
        Python.start(new AndroidPlatform(context.getApplicationContext()));
        initialized = true;
    }

    public static boolean isStarted() {
        return initialized || Python.isStarted();
    }

    public static synchronized String getRuntimeInfo(Context context) {
        start(context);
        PyObject runtime = Python.getInstance().getModule("hypogram_runtime");
        return runtime.callAttr("runtime_info").toJava(String.class);
    }

    public static synchronized String inspectLegacyPlugin(Context context, String source) {
        start(context);
        PyObject runtime = Python.getInstance().getModule("hypogram_runtime");
        return runtime.callAttr("inspect_legacy_plugin", source).toJava(String.class);
    }

    public static synchronized void loadPlugin(Context context, HypoGramPluginManager.PluginInfo plugin) {
        start(context);
        Python.getInstance().getModule("hypogram_runtime")
                .callAttr("load_plugin", plugin.id, plugin.directory.getAbsolutePath(), plugin.entrypoint,
                        HypoGramPluginManager.getGrantedPermissions(context, plugin.id));
    }

    public static synchronized void dispatchEvent(String eventName, String payload) {
        if (!isStarted()) {
            return;
        }
        Python.getInstance().getModule("hypogram_runtime")
                .callAttr("dispatch_event", eventName, payload == null ? "{}" : payload);
    }

    public static synchronized void unloadPlugin(Context context, String pluginId) {
        if (!isStarted()) {
            return;
        }
        Python.getInstance().getModule("hypogram_runtime").callAttr("unload_plugin", pluginId);
    }
}
