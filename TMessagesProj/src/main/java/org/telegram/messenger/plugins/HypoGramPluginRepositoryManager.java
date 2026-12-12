package org.telegram.messenger.plugins;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * HTTPS-only plugin catalog and package downloader.
 * Catalog hashes provide content integrity; pinned RSA keys authenticate package publishers.
 */
public final class HypoGramPluginRepositoryManager {

    private static final String PREFS = "hypogram_plugin_repositories";
    private static final String KEY_URLS = "urls";
    private static final String KEY_PUBLIC_KEY_PREFIX = "publisher_key_";
    private static final int MAX_CATALOG_BYTES = 1024 * 1024;
    private static final int MAX_PLUGIN_BYTES = 20 * 1024 * 1024;

    private HypoGramPluginRepositoryManager() {
    }

    public static final class Candidate {
        public final String id;
        public final String name;
        public final String version;
        public final String downloadUrl;
        public final String sha256;
        public final int apiVersion;
        public final String signature;
        public final String repositoryUrl;

        Candidate(String id, String name, String version, String downloadUrl, String sha256,
                  int apiVersion, String signature, String repositoryUrl) {
            this.id = id;
            this.name = name;
            this.version = version;
            this.downloadUrl = downloadUrl;
            this.sha256 = sha256;
            this.apiVersion = apiVersion;
            this.signature = signature;
            this.repositoryUrl = repositoryUrl;
        }
    }

    public static List<String> getRepositories(Context context) {
        Set<String> stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet(KEY_URLS, Collections.emptySet());
        return new ArrayList<>(new TreeSet<>(stored));
    }

    public static void addRepository(Context context, String url, String publicKeyBase64) throws Exception {
        String normalized = validateHttpsUrl(url);
        java.security.PublicKey key = decodePublisherKey(publicKeyBase64);
        Set<String> urls = new TreeSet<>(getRepositories(context));
        urls.add(normalized);
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putStringSet(KEY_URLS, urls)
                .putString(KEY_PUBLIC_KEY_PREFIX + normalized, android.util.Base64.encodeToString(
                        key.getEncoded(), android.util.Base64.NO_WRAP))
                .apply();
    }

    public static String getPublisherFingerprint(Context context, String repositoryUrl) throws Exception {
        String encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_PUBLIC_KEY_PREFIX + repositoryUrl, null);
        if (encoded == null) {
            return "Unsigned repository";
        }
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(
                android.util.Base64.decode(encoded, android.util.Base64.DEFAULT));
        String hex = toHex(digest);
        return hex.replaceAll("(..)", "$1:").replaceAll(":$", "");
    }

    public static boolean hasTrustedPublisherKey(Context context, String repositoryUrl) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .contains(KEY_PUBLIC_KEY_PREFIX + repositoryUrl);
    }

    private static java.security.PublicKey decodePublisherKey(String encoded) throws Exception {
        if (encoded == null || encoded.trim().isEmpty()) {
            throw new IllegalArgumentException("Publisher RSA public key is required");
        }
        byte[] bytes = android.util.Base64.decode(encoded.trim(), android.util.Base64.DEFAULT);
        if (bytes.length < 128 || bytes.length > 2048) {
            throw new IllegalArgumentException("Invalid publisher public key size");
        }
        java.security.PublicKey key = java.security.KeyFactory.getInstance("RSA")
                .generatePublic(new java.security.spec.X509EncodedKeySpec(bytes));
        if (!(key instanceof java.security.interfaces.RSAPublicKey)
                || ((java.security.interfaces.RSAPublicKey) key).getModulus().bitLength() < 2048) {
            throw new IllegalArgumentException("Publisher RSA key must be at least 2048 bits");
        }
        return key;
    }

    public static void removeRepository(Context context, String url) {
        Set<String> urls = new TreeSet<>(getRepositories(context));
        urls.remove(url);
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY_URLS, urls).remove(KEY_PUBLIC_KEY_PREFIX + url).apply();
    }

    public static List<Candidate> fetchCatalog(String repositoryUrl) throws Exception {
        String url = validateHttpsUrl(repositoryUrl);
        byte[] bytes = readUrl(url, MAX_CATALOG_BYTES);
        JSONObject root = new JSONObject(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
        if (root.optInt("schema_version", -1) != 1) {
            throw new IllegalArgumentException("Unsupported plugin catalog schema");
        }
        JSONArray plugins = root.optJSONArray("plugins");
        if (plugins == null || plugins.length() > 500) {
            throw new IllegalArgumentException("Invalid plugin catalog");
        }
        List<Candidate> result = new ArrayList<>();
        for (int i = 0; i < plugins.length(); i++) {
            JSONObject item = plugins.getJSONObject(i);
            String id = item.optString("id", "");
            String name = item.optString("name", "").trim();
            String version = item.optString("version", "").trim();
            String download = validateHttpsUrl(item.optString("download_url", ""));
            String hash = item.optString("sha256", "").toLowerCase(Locale.US);
            int api = item.optInt("api_version", -1);
            String signature = item.optString("signature", "");
            if (!id.matches("[a-z0-9][a-z0-9_-]{1,63}") || name.isEmpty()
                    || name.length() > 80 || version.isEmpty() || version.length() > 40
                    || !hash.matches("[a-f0-9]{64}") || signature.isEmpty()) {
                throw new IllegalArgumentException("Invalid catalog entry at index " + i);
            }
            result.add(new Candidate(id, name, version, download, hash, api, signature, url));
        }
        return result;
    }

    public static HypoGramPluginManager.PluginInfo downloadAndInstall(Context context,
                                                                       String downloadUrl,
                                                                       String expectedSha256) throws Exception {
        return downloadAndInstallInternal(context, downloadUrl, expectedSha256, null);
    }

    public static HypoGramPluginManager.PluginInfo downloadAndInstall(Context context, Candidate candidate) throws Exception {
        return downloadAndInstallInternal(context, candidate.downloadUrl, candidate.sha256, candidate);
    }

    private static HypoGramPluginManager.PluginInfo downloadAndInstallInternal(Context context,
                                                                                 String downloadUrl,
                                                                                 String expectedSha256,
                                                                                 Candidate expected) throws Exception {
        String safeUrl = validateHttpsUrl(downloadUrl);
        String expectedHash = expectedSha256 == null ? "" : expectedSha256.toLowerCase(Locale.US);
        if (!expectedHash.isEmpty() && !expectedHash.matches("[a-f0-9]{64}")) {
            throw new IllegalArgumentException("Invalid SHA-256 value");
        }
        File temporary = File.createTempFile("hypogram-plugin-", ".zip", context.getCacheDir());
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = openUrl(safeUrl);
                 FileOutputStream output = new FileOutputStream(temporary)) {
                byte[] buffer = new byte[8192];
                int count;
                long total = 0;
                while ((count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_PLUGIN_BYTES) {
                        throw new IllegalArgumentException("Plugin package exceeds 20 MB");
                    }
                    digest.update(buffer, 0, count);
                    output.write(buffer, 0, count);
                }
            }
            String actual = toHex(digest.digest());
            if (!expectedHash.isEmpty() && !MessageDigest.isEqual(
                    expectedHash.getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                    actual.getBytes(java.nio.charset.StandardCharsets.US_ASCII))) {
                throw new SecurityException("Plugin package SHA-256 does not match the catalog");
            }
            if (expected != null) {
                verifyPublisherSignature(context, expected, temporary);
                validateArchiveManifest(temporary, expected);
            }
            try (InputStream input = new FileInputStream(temporary)) {
                return HypoGramPluginManager.install(context, input);
            }
        } finally {
            //noinspection ResultOfMethodCallIgnored
            temporary.delete();
        }
    }


    private static void verifyPublisherSignature(Context context, Candidate candidate, File archive) throws Exception {
        String encodedKey = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_PUBLIC_KEY_PREFIX + candidate.repositoryUrl, null);
        if (encodedKey == null) {
            throw new SecurityException("This repository has no pinned publisher key. Add it again with the publisher RSA public key.");
        }
        java.security.PublicKey key = decodePublisherKey(encodedKey);
        byte[] signatureBytes;
        try {
            signatureBytes = android.util.Base64.decode(candidate.signature, android.util.Base64.DEFAULT);
        } catch (IllegalArgumentException error) {
            throw new SecurityException("Invalid publisher signature encoding");
        }
        if (signatureBytes.length < 256 || signatureBytes.length > 1024) {
            throw new SecurityException("Invalid RSA signature length");
        }
        java.security.Signature verifier = java.security.Signature.getInstance("SHA256withRSA");
        verifier.initVerify(key);
        try (InputStream input = new FileInputStream(archive)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                verifier.update(buffer, 0, count);
            }
        }
        if (!verifier.verify(signatureBytes)) {
            throw new SecurityException("Plugin publisher signature verification failed");
        }
    }

    private static void validateArchiveManifest(File archive, Candidate expected) throws Exception {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(archive)) {
            java.util.zip.ZipEntry entry = zip.getEntry(HypoGramPluginManager.MANIFEST_FILE);
            if (entry == null || entry.getSize() > 64 * 1024) {
                throw new IllegalArgumentException("Package manifest is missing or too large");
            }
            try (InputStream input = zip.getInputStream(entry);
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (output.size() + count > 64 * 1024) {
                        throw new IllegalArgumentException("Package manifest is too large");
                    }
                    output.write(buffer, 0, count);
                }
                JSONObject manifest = new JSONObject(new String(output.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
                if (!expected.id.equals(manifest.optString("id"))
                        || !expected.version.equals(manifest.optString("version"))
                        || expected.apiVersion != manifest.optInt("api_version", -1)) {
                    throw new SecurityException("Downloaded package does not match the catalog entry");
                }
            }
        }
    }

    private static String validateHttpsUrl(String value) throws Exception {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("A repository URL is required");
        }
        URL url = new URL(value.trim());
        if (!"https".equalsIgnoreCase(url.getProtocol()) || url.getHost() == null
                || url.getHost().isEmpty() || url.getUserInfo() != null) {
            throw new IllegalArgumentException("Only public HTTPS URLs are supported");
        }
        return url.toExternalForm();
    }

    private static byte[] readUrl(String url, int maxBytes) throws Exception {
        try (InputStream input = openUrl(url); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > maxBytes) {
                    throw new IllegalArgumentException("Remote catalog is too large");
                }
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
    }

    private static InputStream openUrl(String address) throws Exception {
        URL current = new URL(validateHttpsUrl(address));
        for (int redirect = 0; redirect <= 3; redirect++) {
            HttpURLConnection connection = (HttpURLConnection) current.openConnection();
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(20000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "HypoGram-PluginManager/1");
            connection.setRequestProperty("Accept", "application/zip, application/json, */*");
            int status = connection.getResponseCode();
            if (status >= 200 && status < 300) {
                try {
                    InputStream stream = connection.getInputStream();
                    return new FilterInputStream(stream) {
                        @Override
                        public void close() throws IOException {
                            try {
                                super.close();
                            } finally {
                                connection.disconnect();
                            }
                        }
                    };
                } catch (Exception error) {
                    connection.disconnect();
                    throw error;
                }
            }
            if (status >= 300 && status < 400) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();
                if (location == null || redirect == 3) {
                    throw new IllegalArgumentException("Too many or invalid HTTPS redirects");
                }
                current = new URL(current, location);
                validateHttpsUrl(current.toExternalForm());
                continue;
            }
            connection.disconnect();
            throw new IllegalArgumentException("Download failed with HTTP " + status);
        }
        throw new IllegalArgumentException("Unable to download URL");
    }

    private static String toHex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            builder.append(String.format(Locale.US, "%02x", value & 0xff));
        }
        return builder.toString();
    }
}
