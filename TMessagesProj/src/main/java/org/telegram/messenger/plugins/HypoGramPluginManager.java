package org.telegram.messenger.plugins;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Local plugin package storage and lifecycle metadata.
 *
 * Packages are treated as untrusted executable code. Installation validates the
 * archive structure and manifest, but does not sandbox Python code or verify a
 * publisher signature. The UI must keep that distinction visible to users.
 */
public final class HypoGramPluginManager {

    public static final String MANIFEST_FILE = "hypogram.plugin.json";
    public static final int PLUGIN_API_VERSION = 1;
    private static final String PREFS = "hypogram_plugins";
    private static final String KEY_ENABLED = "enabled_";
    private static final String KEY_GRANTED = "granted_";
    private static final String KEY_SAFE_MODE = "safe_mode";
    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9][a-z0-9_-]{1,63}");
    private static final int MAX_FILES = 256;
    private static final long MAX_TOTAL_BYTES = 20L * 1024L * 1024L;
    private static final long MAX_FILE_BYTES = 5L * 1024L * 1024L;

    private HypoGramPluginManager() {
    }

    /** Load plugins explicitly enabled by the user after Telegram finishes initialization. */
    public static void loadEnabledPlugins(Context context) {
        loadEnabledPluginsInternal(context, true);
    }

    private static void loadEnabledPluginsInternal(Context context, boolean startup) {
        if (context == null || isSafeMode(context)) {
            return;
        }
        boolean anyLoaded = false;
        for (PluginInfo plugin : getInstalled(context)) {
            if (!plugin.isEnabled(context) || !arePermissionsGranted(context, plugin)) {
                continue;
            }
            try {
                HypoGramPythonRuntime.loadPlugin(context, plugin);
                anyLoaded = true;
            } catch (Exception error) {
                // A broken plugin must not prevent Telegram or other plugins from starting.
                org.telegram.messenger.FileLog.e(error);
            }
        }
        if (anyLoaded) {
            HypoGramHookManager.dispatchEvent(startup ? "app.initialized" : "plugins.restored", "{}");
        }
    }

    public static boolean isSafeMode(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SAFE_MODE, false);
    }

    /** Safe mode unloads active plugins immediately but preserves their enabled preferences. */
    public static void setSafeMode(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_SAFE_MODE, enabled).apply();
        if (enabled) {
            for (PluginInfo plugin : getInstalled(context)) {
                if (plugin.isEnabled(context)) {
                    try {
                        HypoGramPythonRuntime.unloadPlugin(context, plugin.id);
                    } catch (Exception error) {
                        org.telegram.messenger.FileLog.e(error);
                    }
                }
            }
        } else {
            loadEnabledPluginsInternal(context, false);
        }
    }

    public static final class PluginInfo {
        public final String id;
        public final String name;
        public final String version;
        public final int apiVersion;
        public final String entrypoint;
        public final List<String> permissions;
        public final File directory;

        PluginInfo(String id, String name, String version, int apiVersion,
                   String entrypoint, List<String> permissions, File directory) {
            this.id = id;
            this.name = name;
            this.version = version;
            this.apiVersion = apiVersion;
            this.entrypoint = entrypoint;
            this.permissions = Collections.unmodifiableList(new ArrayList<>(permissions));
            this.directory = directory;
        }

        public boolean isEnabled(Context context) {
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getBoolean(KEY_ENABLED + id, false);
        }
    }

    public static PluginInfo install(Context context, InputStream input) throws IOException, JSONException {
        if (context == null || input == null) {
            throw new IllegalArgumentException("Context and plugin archive are required");
        }
        File root = getPluginRoot(context);
        if (!root.exists() && !root.mkdirs()) {
            throw new IOException("Unable to create plugin directory");
        }
        File staging = new File(root, ".install-" + System.nanoTime());
        if (!staging.mkdirs()) {
            throw new IOException("Unable to create plugin staging directory");
        }

        boolean committed = false;
        try {
            extractArchive(input, staging);
            File manifest = new File(staging, MANIFEST_FILE);
            if (!manifest.isFile() || manifest.length() > 64 * 1024) {
                throw new IOException("Plugin manifest is missing or too large");
            }
            PluginInfo parsed = parseManifest(readText(manifest), staging);
            File entry = new File(staging, parsed.entrypoint);
            if (!entry.isFile()) {
                throw new IOException("Plugin entry point does not exist");
            }

            File destination = new File(root, parsed.id);
            File backup = new File(root, ".backup-" + parsed.id);
            SharedPreferences preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            boolean wasEnabled = preferences.getBoolean(KEY_ENABLED + parsed.id, false);
            PluginInfo previous = null;
            if (destination.exists()) {
                try {
                    previous = readPlugin(destination);
                } catch (Exception ignored) {
                    // A corrupt previous install can still be replaced by a valid package.
                }
            }
            if (wasEnabled) {
                HypoGramPythonRuntime.unloadPlugin(context, parsed.id);
            }
            deleteRecursively(backup);
            boolean movedPrevious = !destination.exists() || destination.renameTo(backup);
            if (!movedPrevious) {
                reloadPrevious(context, previous, wasEnabled);
                throw new IOException("Unable to stage existing plugin version");
            }
            if (!staging.renameTo(destination)) {
                if (backup.exists()) {
                    backup.renameTo(destination);
                }
                reloadPrevious(context, previous, wasEnabled);
                throw new IOException("Unable to commit plugin package");
            }
            deleteRecursively(backup);
            committed = true;
            PluginInfo installed = readPlugin(destination);
            if (wasEnabled && !isSafeMode(context)) {
                try {
                    HypoGramPythonRuntime.loadPlugin(context, installed);
                } catch (Exception error) {
                    setEnabled(context, parsed.id, false);
                    org.telegram.messenger.FileLog.e(error);
                }
            }
            return installed;
        } finally {
            if (!committed) {
                deleteRecursively(staging);
            }
        }
    }

    /** Import a single-file exteraGram-style Python plugin using its literal metadata. */
    public static PluginInfo installLegacyPythonFile(Context context, InputStream input) throws Exception {
        if (input == null) {
            throw new IllegalArgumentException("Python plugin file is required");
        }
        ByteArrayOutputStream sourceBytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (sourceBytes.size() + count > MAX_FILE_BYTES) {
                throw new IOException("Python plugin file exceeds 5 MB");
            }
            sourceBytes.write(buffer, 0, count);
        }
        String source = new String(sourceBytes.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        String manifest = HypoGramPythonRuntime.inspectLegacyPlugin(context, source);
        ByteArrayOutputStream archiveBytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(archiveBytes)) {
            zip.putNextEntry(new ZipEntry(MANIFEST_FILE));
            zip.write(manifest.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("plugin.py"));
            zip.write(sourceBytes.toByteArray());
            zip.closeEntry();
        }
        try (InputStream archive = new ByteArrayInputStream(archiveBytes.toByteArray())) {
            return install(context, archive);
        }
    }

    public static List<PluginInfo> getInstalled(Context context) {
        File root = getPluginRoot(context);
        File[] children = root.listFiles();
        List<PluginInfo> result = new ArrayList<>();
        if (children == null) {
            return result;
        }
        for (File child : children) {
            if (child.isDirectory() && !child.getName().startsWith(".")) {
                try {
                    result.add(readPlugin(child));
                } catch (Exception ignored) {
                    // Ignore incomplete or manually modified plugin directories.
                }
            }
        }
        return result;
    }

    public static List<String> getGrantedPermissions(Context context, String id) {
        Set<String> granted = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet(KEY_GRANTED + id, Collections.emptySet());
        return new ArrayList<>(granted);
    }

    public static void setGrantedPermissions(Context context, String id, List<String> permissions) {
        requireValidId(id);
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY_GRANTED + id, new HashSet<>(permissions)).apply();
    }

    public static boolean arePermissionsGranted(Context context, PluginInfo plugin) {
        return getGrantedPermissions(context, plugin.id).containsAll(plugin.permissions);
    }

    public static void setEnabled(Context context, String id, boolean enabled) {
        requireValidId(id);
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED + id, enabled).apply();
    }

    public static boolean remove(Context context, String id) {
        requireValidId(id);
        HypoGramPythonRuntime.unloadPlugin(context, id);
        File target = new File(getPluginRoot(context), id);
        boolean removed = !target.exists() || deleteRecursively(target);
        if (removed) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().remove(KEY_ENABLED + id).remove(KEY_GRANTED + id).apply();
        }
        return removed;
    }

    public static File getPluginRoot(Context context) {
        return new File(context.getFilesDir(), "hypogram/plugins");
    }

    public static PluginInfo readPlugin(File directory) throws IOException, JSONException {
        File manifest = new File(directory, MANIFEST_FILE);
        if (!manifest.isFile() || manifest.length() > 64 * 1024) {
            throw new IOException("Invalid plugin manifest");
        }
        return parseManifest(readText(manifest), directory);
    }

    private static PluginInfo parseManifest(String json, File directory) throws JSONException, IOException {
        JSONObject object = new JSONObject(json);
        String id = object.optString("id", "");
        String name = object.optString("name", "").trim();
        String version = object.optString("version", "").trim();
        String entrypoint = object.optString("entrypoint", "").trim();
        int apiVersion = object.optInt("api_version", -1);
        requireValidId(id);
        if (name.isEmpty() || name.length() > 80 || version.isEmpty() || version.length() > 40) {
            throw new IOException("Plugin name or version is invalid");
        }
        if (apiVersion != PLUGIN_API_VERSION) {
            throw new IOException("Incompatible HypoGram plugin API: " + apiVersion);
        }
        if (entrypoint.isEmpty() || entrypoint.startsWith("/") || entrypoint.contains("\\")
                || entrypoint.contains(":") || entrypoint.contains("/") || entrypoint.contains("..")
                || !entrypoint.endsWith(".py")) {
            throw new IOException("Unsafe plugin entry point");
        }
        JSONArray array = object.optJSONArray("permissions");
        List<String> permissions = new ArrayList<>();
        if (array != null) {
            if (array.length() > 32) {
                throw new IOException("Too many plugin permissions");
            }
            for (int i = 0; i < array.length(); i++) {
                String permission = array.optString(i, "");
                if (!permission.matches("[a-z][a-z0-9_.-]{0,63}")
                        || !("events.app".equals(permission) || "events.screen".equals(permission)
                        || "events.chat".equals(permission) || "events.custom".equals(permission))) {
                    throw new IOException("Unknown or unsupported plugin permission: " + permission);
                }
                permissions.add(permission);
            }
        }
        return new PluginInfo(id, name, version, apiVersion, entrypoint, permissions, directory);
    }

    private static void reloadPrevious(Context context, PluginInfo previous, boolean wasEnabled) {
        if (previous != null && wasEnabled && !isSafeMode(context)) {
            try {
                HypoGramPythonRuntime.loadPlugin(context, previous);
            } catch (Exception error) {
                org.telegram.messenger.FileLog.e(error);
            }
        }
    }

    private static void extractArchive(InputStream input, File staging) throws IOException {
        byte[] buffer = new byte[8192];
        long totalBytes = 0;
        int fileCount = 0;
        Set<String> seenPaths = new HashSet<>();
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++fileCount > MAX_FILES) {
                    throw new IOException("Plugin archive contains too many files");
                }
                String name = entry.getName();
                if (name == null || name.isEmpty() || name.length() > 240 || name.startsWith("/")
                        || name.contains("\\") || name.contains(":")) {
                    throw new IOException("Unsafe archive path");
                }
                File output = new File(staging, name);
                String rootPath = staging.getCanonicalPath() + File.separator;
                String outputPath = output.getCanonicalPath();
                if (!outputPath.startsWith(rootPath)) {
                    throw new IOException("Archive path escapes plugin directory");
                }
                if (!seenPaths.add(outputPath)) {
                    throw new IOException("Plugin archive contains duplicate paths");
                }
                if (entry.isDirectory()) {
                    if (entry.getSize() > 0) {
                        throw new IOException("Directory entries must not contain data");
                    }
                    if (!output.exists() && !output.mkdirs()) {
                        throw new IOException("Unable to create plugin folder");
                    }
                    zip.closeEntry();
                    continue;
                }
                File parent = output.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) {
                    throw new IOException("Unable to create plugin folder");
                }
                long written = 0;
                try (FileOutputStream stream = new FileOutputStream(output)) {
                    int count;
                    while ((count = zip.read(buffer)) != -1) {
                        written += count;
                        totalBytes += count;
                        if (written > MAX_FILE_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                            throw new IOException("Plugin archive exceeds size limits");
                        }
                        stream.write(buffer, 0, count);
                    }
                }
                zip.closeEntry();
            }
        }
    }

    private static String readText(File file) throws IOException {
        byte[] bytes = new byte[(int) file.length()];
        try (FileInputStream input = new FileInputStream(file)) {
            int offset = 0;
            while (offset < bytes.length) {
                int count = input.read(bytes, offset, bytes.length - offset);
                if (count < 0) {
                    throw new IOException("Unexpected end of manifest");
                }
                offset += count;
            }
        }
        return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static void requireValidId(String id) {
        if (id == null || !ID_PATTERN.matcher(id).matches()) {
            throw new IllegalArgumentException("Invalid plugin ID");
        }
    }

    private static boolean deleteRecursively(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (!deleteRecursively(child)) {
                        return false;
                    }
                }
            }
        }
        return !file.exists() || file.delete();
    }
}
