package org.telegram.messenger.plugins;

import android.content.Context;

import com.chaquo.python.AndroidPlatform;
import com.chaquo.python.PyObject;
import com.chaquo.python.Python;

/**
 * Owns the process-wide Chaquopy runtime used by HypoGram plugins.
 *
 * The runtime is deliberately lazy: opening Telegram does not initialize Python.
 * Plugin management will start it only after the user enables the plugin engine.
 */
public final class HypoGramPythonRuntime {

    private static final String TAG = "HypoGramPython";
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

    /**
     * Executes a harmless SDK self-check and returns the bundled runtime metadata.
     * This is also used by the debug diagnostics screen and CI smoke tests.
     */
    public static synchronized String getRuntimeInfo(Context context) {
        start(context);
        PyObject runtime = Python.getInstance().getModule("hypogram_runtime");
        PyObject result = runtime.callAttr("runtime_info");
        return result.toJava(String.class);
    }
}
