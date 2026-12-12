package org.telegram.messenger.plugins;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;

import com.chaquo.python.android.AndroidPlatform;
import com.chaquo.python.PyObject;
import com.chaquo.python.Python;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class HypoGramPythonRuntime {

    private static final Object LOCK = new Object();
    private static volatile IHypoGramPluginSandbox sandbox;
    private static volatile Context appContext;
    private static CountDownLatch connectionLatch;
    private static boolean binding;
    private static volatile boolean inspectorStarted;

    private static final ServiceConnection CONNECTION = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            synchronized (LOCK) {
                sandbox = IHypoGramPluginSandbox.Stub.asInterface(service);
                binding = false;
                if (connectionLatch != null) {
                    connectionLatch.countDown();
                }
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            synchronized (LOCK) {
                sandbox = null;
                binding = false;
                if (connectionLatch != null) {
                    connectionLatch.countDown();
                }
            }
        }

        @Override
        public void onBindingDied(ComponentName name) {
            synchronized (LOCK) {
                sandbox = null;
                binding = false;
                if (connectionLatch != null) {
                    connectionLatch.countDown();
                }
            }
        }

        @Override
        public void onNullBinding(ComponentName name) {
            synchronized (LOCK) {
                sandbox = null;
                binding = false;
                if (connectionLatch != null) {
                    connectionLatch.countDown();
                }
            }
        }
    };

    private HypoGramPythonRuntime() {
    }

    public static void start(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("A context is required to start the plugin sandbox");
        }
        appContext = context.getApplicationContext();
        ensureSandbox();
    }

    private static IHypoGramPluginSandbox ensureSandbox() {
        if (sandbox != null) {
            return sandbox;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            throw new IllegalStateException("Plugin sandbox connection must be requested off the main thread");
        }
        CountDownLatch latch;
        synchronized (LOCK) {
            if (sandbox != null) {
                return sandbox;
            }
            if (!binding) {
                binding = true;
                connectionLatch = new CountDownLatch(1);
                Intent intent = new Intent(appContext, HypoGramPluginSandboxService.class);
                boolean accepted = appContext.bindService(intent, CONNECTION, Context.BIND_AUTO_CREATE);
                if (!accepted) {
                    binding = false;
                    connectionLatch.countDown();
                }
            }
            latch = connectionLatch;
        }
        try {
            if (latch == null || !latch.await(20, TimeUnit.SECONDS) || sandbox == null) {
                throw new IllegalStateException("Unable to connect to the isolated plugin sandbox");
            }
            return sandbox;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while connecting to plugin sandbox", error);
        }
    }

    public static boolean isStarted() {
        return sandbox != null;
    }

    public static String getRuntimeInfo(Context context) {
        start(context);
        try {
            return ensureSandbox().getRuntimeInfo();
        } catch (RemoteException error) {
            throw new IllegalStateException("Plugin sandbox is unavailable", error);
        }
    }

    /** Metadata parsing runs in the app process but never executes the imported plugin source. */
    public static synchronized String inspectLegacyPlugin(Context context, String source) {
        if (!inspectorStarted && !Python.isStarted()) {
            Python.start(new AndroidPlatform(context.getApplicationContext()));
        }
        inspectorStarted = true;
        PyObject runtime = Python.getInstance().getModule("hypogram_runtime");
        return runtime.callAttr("inspect_legacy_plugin", source).toJava(String.class);
    }

    public static void loadPlugin(Context context, HypoGramPluginManager.PluginInfo plugin) {
        start(context);
        File archive = null;
        try {
            archive = File.createTempFile("hypogram-sandbox-", ".zip", appContext.getCacheDir());
            try (ZipOutputStream output = new ZipOutputStream(new FileOutputStream(archive))) {
                addDirectoryToZip(plugin.directory, plugin.directory, output, new long[]{0}, new int[]{0});
            }
            try (ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(
                    archive, ParcelFileDescriptor.MODE_READ_ONLY)) {
                ensureSandbox().loadPlugin(plugin.id, plugin.entrypoint, descriptor,
                        HypoGramPluginManager.getGrantedPermissions(context, plugin.id).toArray(new String[0]));
            }
        } catch (Exception error) {
            throw new IllegalStateException("Plugin sandbox failed to load " + plugin.id, error);
        } finally {
            if (archive != null) {
                //noinspection ResultOfMethodCallIgnored
                archive.delete();
            }
        }
    }

    private static void addDirectoryToZip(File root, File current, ZipOutputStream output,
                                          long[] totalBytes, int[] fileCount) throws IOException {
        File[] children = current.listFiles();
        if (children == null) {
            throw new IOException("Unable to read installed plugin directory");
        }
        for (File child : children) {
            if (child.isDirectory()) {
                addDirectoryToZip(root, child, output, totalBytes, fileCount);
                continue;
            }
            if (!child.isFile() || ++fileCount[0] > 256) {
                throw new IOException("Plugin package contains too many files");
            }
            String name = root.toURI().relativize(child.toURI()).getPath();
            if (name.isEmpty() || name.startsWith("/") || name.contains("../") || name.contains("\\\\")) {
                throw new IOException("Unsafe plugin archive path");
            }
            totalBytes[0] += child.length();
            if (totalBytes[0] > 20L * 1024L * 1024L) {
                throw new IOException("Plugin package exceeds 20 MB");
            }
            output.putNextEntry(new ZipEntry(name));
            try (java.io.FileInputStream input = new java.io.FileInputStream(child)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                }
            }
            output.closeEntry();
        }
    }

    public static void dispatchEvent(String eventName, String payload) {
        IHypoGramPluginSandbox current = sandbox;
        if (current == null) {
            return;
        }
        try {
            current.dispatchEvent(eventName, payload == null ? "{}" : payload);
        } catch (RemoteException error) {
            android.util.Log.e("HypoGramPlugins", "Sandbox event delivery failed", error);
        }
    }

    public static void unloadPlugin(Context context, String pluginId) {
        IHypoGramPluginSandbox current = sandbox;
        if (current == null) {
            return;
        }
        try {
            current.unloadPlugin(pluginId);
        } catch (RemoteException error) {
            throw new IllegalStateException("Plugin sandbox unload failed", error);
        }
    }
}
