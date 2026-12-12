package org.telegram.ui;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.Toast;

import org.telegram.messenger.plugins.HypoGramPluginManager;

import java.io.InputStream;
import java.util.Locale;

public final class HypoGramPluginShareReceiver extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Uri uri = getIntent() == null ? null : (Uri) getIntent().getParcelableExtra(Intent.EXTRA_STREAM);
        if (uri == null && getIntent() != null && getIntent().getClipData() != null
                && getIntent().getClipData().getItemCount() > 0) {
            uri = getIntent().getClipData().getItemAt(0).getUri();
        }
        if (uri == null) {
            Toast.makeText(this, "No plugin file was shared", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        final Uri sharedUri = uri;
        new Thread(() -> {
            String message;
            try {
                String name = getDisplayName(sharedUri);
                try (InputStream input = getContentResolver().openInputStream(sharedUri)) {
                    if (input == null) {
                        throw new IllegalArgumentException("Unable to read shared file");
                    }
                    HypoGramPluginManager.PluginInfo plugin = name.toLowerCase(Locale.US).endsWith(".py")
                            ? HypoGramPluginManager.installLegacyPythonFile(getApplicationContext(), input)
                            : HypoGramPluginManager.install(getApplicationContext(), input);
                    message = "Installed " + plugin.name + " (disabled until you enable it)";
                }
            } catch (Exception error) {
                message = "Plugin import failed: " + error.getMessage();
            }
            String result = message;
            runOnUiThread(() -> {
                Toast.makeText(this, result, Toast.LENGTH_LONG).show();
                finish();
            });
        }, "HypoGramSharedPluginImport").start();
    }

    private String getDisplayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    return cursor.getString(index);
                }
            }
        } catch (Exception ignored) {
        }
        String segment = uri.getLastPathSegment();
        return segment == null || segment.trim().isEmpty() ? "plugin.zip" : segment;
    }
}
