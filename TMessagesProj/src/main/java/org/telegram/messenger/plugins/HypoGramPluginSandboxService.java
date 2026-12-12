package org.telegram.messenger.plugins;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;

import com.chaquo.python.android.AndroidPlatform;
import com.chaquo.python.PyObject;
import com.chaquo.python.Python;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Executes plugin Python in a dedicated app process, separate from the Telegram UI process. */
public final class HypoGramPluginSandboxService extends Service {

    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9][a-z0-9_-]{1,63}");
    private final Map<String, ParcelFileDescriptor> archives = new HashMap<>();
    private final Object runtimeLock = new Object();
    private HandlerThread eventThread;
    private Handler eventHandler;
    private boolean started;

    @Override
    public void onCreate() {
        super.onCreate();
        eventThread = new HandlerThread("HypoGramPluginEvents");
        eventThread.start();
        eventHandler = new Handler(eventThread.getLooper());
    }

    private synchronized void ensurePython() {
        if (!started && !Python.isStarted()) {
            Python.start(new AndroidPlatform(getApplicationContext()));
        }
        started = true;
    }

    private PyObject runtime() {
        ensurePython();
        return Python.getInstance().getModule("hypogram_runtime");
    }

    private final IHypoGramPluginSandbox.Stub binder = new IHypoGramPluginSandbox.Stub() {
        @Override
        public String getRuntimeInfo() {
            return runtime().callAttr("runtime_info").toJava(String.class);
        }

        @Override
        public synchronized void loadPlugin(String pluginId, String entrypoint,
                                             ParcelFileDescriptor archive, String[] grantedPermissions)
                throws RemoteException {
            if (pluginId == null || !ID_PATTERN.matcher(pluginId).matches() || archive == null) {
                throw new RemoteException("Invalid sandbox plugin request");
            }
            unloadPlugin(pluginId);
            ParcelFileDescriptor retained = null;
            try {
                retained = ParcelFileDescriptor.dup(archive.getFileDescriptor());
                String archivePath = "/proc/self/fd/" + retained.getFd();
                synchronized (runtimeLock) {
                    runtime().callAttr("load_plugin_archive", pluginId, archivePath, entrypoint,
                            Arrays.asList(grantedPermissions == null ? new String[0] : grantedPermissions));
                }
                archives.put(pluginId, retained);
            } catch (Exception error) {
                if (retained != null) {
                    try {
                        retained.close();
                    } catch (Exception ignored) {
                    }
                }
                throw new RemoteException("Plugin sandbox load failed: " + error.getMessage());
            }
        }

        @Override
        public synchronized void unloadPlugin(String pluginId) {
            try {
                synchronized (runtimeLock) {
                    if (Python.isStarted()) {
                        Python.getInstance().getModule("hypogram_runtime").callAttr("unload_plugin", pluginId);
                    }
                }
            } catch (Exception error) {
                android.util.Log.e("HypoGramSandbox", "Plugin unload failed: " + pluginId, error);
            } finally {
                ParcelFileDescriptor descriptor = archives.remove(pluginId);
                if (descriptor != null) {
                    try {
                        descriptor.close();
                    } catch (Exception ignored) {
                    }
                }
            }
        }

        @Override
        public void dispatchEvent(String eventName, String jsonPayload) {
            if (eventHandler == null || eventName == null
                    || !eventName.matches("[a-z][a-z0-9_.-]{0,63}")) {
                return;
            }
            String payload = jsonPayload == null ? "{}" : jsonPayload;
            eventHandler.post(() -> {
                synchronized (runtimeLock) {
                    try {
                        runtime().callAttr("dispatch_event", eventName, payload);
                    } catch (Exception error) {
                        android.util.Log.e("HypoGramSandbox", "Plugin event dispatch failed: " + eventName, error);
                    }
                }
            });
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public synchronized void onDestroy() {
        for (String id : archives.keySet().toArray(new String[0])) {
            try {
                binder.unloadPlugin(id);
            } catch (RemoteException ignored) {
            }
        }
        if (eventThread != null) {
            eventThread.quitSafely();
        }
        super.onDestroy();
    }
}
