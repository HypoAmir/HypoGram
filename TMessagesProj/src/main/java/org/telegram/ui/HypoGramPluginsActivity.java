package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.AlertDialog;
import android.content.Context;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.content.Intent;
import android.net.Uri;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.text.InputType;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.plugins.HypoGramPluginManager;
import org.telegram.messenger.plugins.HypoGramPythonRuntime;
import org.telegram.messenger.plugins.HypoGramPluginRepositoryManager;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.io.InputStream;
import java.util.List;

public class HypoGramPluginsActivity extends BaseFragment {

    private static final int REQUEST_PLUGIN_ARCHIVE = 7104;
    private LinearLayout content;
    private boolean busy;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle("HypoGram plugins");
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(18), dp(16), dp(28));
        scroll.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        rebuild(context);
        fragmentView = scroll;
        return fragmentView;
    }

    private void rebuild(Context context) {
        if (content == null) {
            return;
        }
        content.removeAllViews();

        TextView warning = new TextView(context);
        warning.setText("Plugins run in a separate process, which helps keep plugin crashes and slow callbacks away from Telegram's UI process. They still share HypoGram's app UID and Android permissions, so this is not a security sandbox. SDK event capabilities are enforced, but arbitrary Python code must still be trusted. Local files and direct links are unsigned; repository downloads require a pinned publisher key and a valid signature.");
        warning.setTextSize(13);
        warning.setLineSpacing(dp(3), 1f);
        warning.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        content.addView(warning, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 0, 0, 14));

        LinearLayout safeModeRow = new LinearLayout(context);
        safeModeRow.setOrientation(LinearLayout.HORIZONTAL);
        safeModeRow.setGravity(Gravity.CENTER_VERTICAL);
        safeModeRow.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable safeBackground = new GradientDrawable();
        safeBackground.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        safeBackground.setCornerRadius(dp(14));
        safeBackground.setStroke(dp(1), Theme.getColor(Theme.key_divider));
        safeModeRow.setBackground(safeBackground);
        content.addView(safeModeRow, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 0, 0, 14));

        LinearLayout safeLabels = new LinearLayout(context);
        safeLabels.setOrientation(LinearLayout.VERTICAL);
        safeModeRow.addView(safeLabels, new LinearLayout.LayoutParams(0, LayoutHelper.WRAP_CONTENT, 1f));
        TextView safeTitle = new TextView(context);
        safeTitle.setText("Safe mode");
        safeTitle.setTextSize(15);
        safeTitle.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        safeTitle.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        safeLabels.addView(safeTitle);
        TextView safeDescription = new TextView(context);
        safeDescription.setText("Unload plugins now and skip them until safe mode is turned off.");
        safeDescription.setTextSize(12);
        safeDescription.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        safeLabels.addView(safeDescription);

        Switch safeSwitch = new Switch(context);
        safeSwitch.setChecked(HypoGramPluginManager.isSafeMode(context));
        safeModeRow.addView(safeSwitch, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 12, 0, 0, 0));
        safeSwitch.setOnCheckedChangeListener((button, checked) -> {
            safeSwitch.setEnabled(false);
            new Thread(() -> {
                HypoGramPluginManager.setSafeMode(context, checked);
                AndroidUtilities.runOnUIThread(() -> {
                    safeSwitch.setEnabled(true);
                    Toast.makeText(context, checked ? "Safe mode enabled" : "Safe mode disabled", Toast.LENGTH_SHORT).show();
                    rebuild(context);
                });
            }, "HypoGramPluginSafeMode").start();
        });

        TextView importButton = makeButton(context, "＋  Install plugin from ZIP");
        importButton.setOnClickListener(v -> openArchivePicker());
        content.addView(importButton, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, dp(52), 0, 0, 0, 0, 0, 9));

        TextView repositoryButton = makeButton(context, "Browse plugin repositories");
        repositoryButton.setOnClickListener(v -> showSavedRepositories(context));
        content.addView(repositoryButton, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, dp(48), 0, 0, 0, 0, 0, 9));

        TextView urlButton = makeButton(context, "Install from HTTPS link");
        urlButton.setOnClickListener(v -> showDirectUrlDialog(context));
        content.addView(urlButton, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, dp(48), 0, 0, 0, 0, 0, 16));

        TextView section = new TextView(context);
        section.setText("INSTALLED PLUGINS");
        section.setTextSize(12);
        section.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        section.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        content.addView(section, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 0, 0, 10));

        List<HypoGramPluginManager.PluginInfo> plugins = HypoGramPluginManager.getInstalled(context);
        if (plugins.isEmpty()) {
            TextView empty = new TextView(context);
            empty.setText("No plugins installed yet. Import a HypoGram plugin ZIP to get started.");
            empty.setTextSize(14);
            empty.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            empty.setPadding(dp(16), dp(20), dp(16), dp(20));
            content.addView(empty, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }
        for (HypoGramPluginManager.PluginInfo plugin : plugins) {
            addPluginCard(context, plugin);
        }

        TextView footer = new TextView(context);
        footer.setText("Plugin API 1 · Python 3.11 · Chaquopy 17.2");
        footer.setTextSize(11);
        footer.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        content.addView(footer, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 20, 0, 0));
    }

    private void addPluginCard(Context context, HypoGramPluginManager.PluginInfo plugin) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(13), dp(15), dp(13));
        GradientDrawable background = new GradientDrawable();
        background.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        background.setCornerRadius(dp(16));
        background.setStroke(dp(1), Theme.getColor(Theme.key_divider));
        card.setBackground(background);
        content.addView(card, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 0, 0, 10));

        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setOrientation(LinearLayout.HORIZONTAL);
        card.addView(top, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(LinearLayout.VERTICAL);
        top.addView(labels, new LinearLayout.LayoutParams(0, LayoutHelper.WRAP_CONTENT, 1f));

        TextView name = new TextView(context);
        name.setText(plugin.name);
        name.setTextSize(16);
        name.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        name.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        labels.addView(name);

        TextView version = new TextView(context);
        version.setText("v" + plugin.version + " · " + plugin.id);
        version.setTextSize(12);
        version.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        labels.addView(version);

        Switch enabled = new Switch(context);
        enabled.setText("Enabled");
        enabled.setTextSize(12);
        enabled.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        enabled.setChecked(plugin.isEnabled(context));
        top.addView(enabled, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 12, 0, 0, 0));
        enabled.setOnCheckedChangeListener((button, checked) -> togglePlugin(context, plugin, enabled, checked));

        if (!plugin.permissions.isEmpty()) {
            TextView permissions = new TextView(context);
            permissions.setText("Declared permissions: " + android.text.TextUtils.join(", ", plugin.permissions));
            permissions.setTextSize(12);
            permissions.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            card.addView(permissions, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));
        }

        TextView remove = makeButton(context, "Remove plugin");
        remove.setTextColor(0xffd84a4a);
        card.addView(remove, LayoutHelper.createLinear(
                LayoutHelper.WRAP_CONTENT, dp(40), 0, 10, 0, 0));
        remove.setOnClickListener(v -> new AlertDialog.Builder(context)
                .setTitle("Remove " + plugin.name + "?")
                .setMessage("The plugin files and its enabled state will be deleted.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Remove", (dialog, which) -> {
                    if (busy) {
                        return;
                    }
                    busy = true;
                    new Thread(() -> {
                        String failure = null;
                        try {
                            if (plugin.isEnabled(context)) {
                                HypoGramPythonRuntime.unloadPlugin(context, plugin.id);
                            }
                            if (!HypoGramPluginManager.remove(context, plugin.id)) {
                                failure = "Could not remove plugin files";
                            }
                        } catch (Exception error) {
                            failure = "Could not unload plugin: " + error.getMessage();
                        }
                        String result = failure;
                        AndroidUtilities.runOnUIThread(() -> {
                            busy = false;
                            if (result == null) {
                                rebuild(context);
                            } else {
                                Toast.makeText(context, result, Toast.LENGTH_LONG).show();
                            }
                        });
                    }, "HypoGramPluginRemoval").start();
                }).show());
    }

    private void togglePlugin(Context context, HypoGramPluginManager.PluginInfo plugin, Switch control, boolean enabled) {
        if (enabled && !HypoGramPluginManager.arePermissionsGranted(context, plugin)) {
            String[] permissions = plugin.permissions.toArray(new String[0]);
            boolean[] selected = new boolean[permissions.length];
            List<String> previouslyGranted = HypoGramPluginManager.getGrantedPermissions(context, plugin.id);
            for (int i = 0; i < permissions.length; i++) {
                selected[i] = previouslyGranted.contains(permissions[i]);
            }
            new AlertDialog.Builder(context)
                    .setTitle("Plugin permissions")
                    .setMessage("Choose which capabilities this plugin may use. Unselected capabilities will be blocked by the SDK.")
                    .setMultiChoiceItems(permissions, selected, (dialog, which, checked) -> selected[which] = checked)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Allow selected", (dialog, which) -> {
                        List<String> granted = new java.util.ArrayList<>();
                        for (int i = 0; i < permissions.length; i++) {
                            if (selected[i]) {
                                granted.add(permissions[i]);
                            }
                        }
                        HypoGramPluginManager.setGrantedPermissions(context, plugin.id, granted);
                        if (granted.containsAll(plugin.permissions)) {
                            togglePlugin(context, plugin, control, true);
                        } else {
                            control.setOnCheckedChangeListener(null);
                            control.setChecked(false);
                            control.setOnCheckedChangeListener((button, checked) -> togglePlugin(context, plugin, control, checked));
                            Toast.makeText(context, "Required plugin capabilities were not granted", Toast.LENGTH_LONG).show();
                        }
                    })
                    .show();
            return;
        }
        if (HypoGramPluginManager.isSafeMode(context)) {
            HypoGramPluginManager.setEnabled(context, plugin.id, enabled);
            rebuild(context);
            Toast.makeText(context, enabled
                    ? "Saved as enabled; Safe mode is blocking plugin execution"
                    : "Plugin disabled", Toast.LENGTH_LONG).show();
            return;
        }
        if (busy) {
            return;
        }
        busy = true;
        control.setEnabled(false);
        new Thread(() -> {
            Exception failure = null;
            try {
                if (enabled) {
                    HypoGramPythonRuntime.loadPlugin(context, plugin);
                } else {
                    HypoGramPythonRuntime.unloadPlugin(context, plugin.id);
                }
                HypoGramPluginManager.setEnabled(context, plugin.id, enabled);
            } catch (Exception e) {
                failure = e;
            }
            Exception result = failure;
            AndroidUtilities.runOnUIThread(() -> {
                busy = false;
                if (result != null) {
                    control.setOnCheckedChangeListener(null);
                    control.setChecked(!enabled);
                    control.setOnCheckedChangeListener((button, checked) -> togglePlugin(context, plugin, control, checked));
                    control.setEnabled(true);
                    Toast.makeText(context, "Plugin action failed: " + result.getMessage(), Toast.LENGTH_LONG).show();
                } else {
                    rebuild(context);
                    Toast.makeText(context, enabled ? "Plugin enabled" : "Plugin disabled", Toast.LENGTH_SHORT).show();
                }
            });
        }, "HypoGramPluginLifecycle").start();
    }

    private void showAddRepositoryDialog(Context context) {
        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        EditText urlInput = new EditText(context);
        urlInput.setSingleLine(true);
        urlInput.setTextSize(14);
        urlInput.setHint("HTTPS catalog URL");
        urlInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        form.addView(urlInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        EditText keyInput = new EditText(context);
        keyInput.setTextSize(12);
        keyInput.setMinLines(2);
        keyInput.setMaxLines(4);
        keyInput.setHint("Publisher RSA public key (Base64 X.509 DER)");
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        form.addView(keyInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));
        new AlertDialog.Builder(context)
                .setTitle("Add signed plugin repository")
                .setMessage("Pin the publisher's RSA public key. The catalog must include a Base64 RSA signature for every ZIP, made with the matching private key. Verify the key fingerprint with the publisher through an independent channel before trusting it.")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Verify & add", (dialog, which) -> {
                    String url = urlInput.getText().toString().trim();
                    String publicKey = keyInput.getText().toString().trim();
                    new Thread(() -> {
                        String error = null;
                        String fingerprint = null;
                        try {
                            HypoGramPluginRepositoryManager.addRepository(context, url, publicKey);
                            fingerprint = HypoGramPluginRepositoryManager.getPublisherFingerprint(context, url);
                        } catch (Exception e) {
                            error = e.getMessage();
                        }
                        String result = error;
                        String keyFingerprint = fingerprint;
                        AndroidUtilities.runOnUIThread(() -> {
                            if (result != null) {
                                Toast.makeText(context, "Repository error: " + result, Toast.LENGTH_LONG).show();
                            } else {
                                new AlertDialog.Builder(context)
                                        .setTitle("Publisher key pinned")
                                        .setMessage("SHA-256 fingerprint:\n" + keyFingerprint
                                                + "\n\nOnly install plugins if this fingerprint matches the publisher's independently published key.")
                                        .setPositiveButton("Continue", (d, w) -> showSavedRepositories(context))
                                        .show();
                            }
                        });
                    }, "HypoGramRepository").start();
                }).show();
    }

    private void showSavedRepositories(Context context) {
        List<String> repositories = HypoGramPluginRepositoryManager.getRepositories(context);
        List<String> options = new java.util.ArrayList<>(repositories);
        options.add("＋ Add repository");
        if (options.size() == 1) {
            showAddRepositoryDialog(context);
            return;
        }
        String[] labels = options.toArray(new String[0]);
        new AlertDialog.Builder(context)
                .setTitle("Plugin repositories")
                .setItems(labels, (dialog, which) -> {
                    if (which == labels.length - 1) {
                        showAddRepositoryDialog(context);
                    } else {
                        fetchRepository(context, repositories.get(which));
                    }
                })
                .setNegativeButton("Close", null)
                .setNeutralButton("Remove repository", (dialog, which) -> showRemoveRepositoryDialog(context, repositories))
                .show();
    }

    private void showRemoveRepositoryDialog(Context context, List<String> repositories) {
        if (repositories.isEmpty()) {
            return;
        }
        String[] labels = repositories.toArray(new String[0]);
        new AlertDialog.Builder(context)
                .setTitle("Remove repository")
                .setItems(labels, (dialog, which) -> {
                    HypoGramPluginRepositoryManager.removeRepository(context, repositories.get(which));
                    Toast.makeText(context, "Repository removed", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void fetchRepository(Context context, String url) {
        Toast.makeText(context, "Loading plugin catalog…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            List<HypoGramPluginRepositoryManager.Candidate> candidates = null;
            String error = null;
            try {
                candidates = HypoGramPluginRepositoryManager.fetchCatalog(url);
            } catch (Exception e) {
                error = e.getMessage();
            }
            List<HypoGramPluginRepositoryManager.Candidate> result = candidates;
            String failure = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (failure != null) {
                    Toast.makeText(context, "Catalog error: " + failure, Toast.LENGTH_LONG).show();
                    return;
                }
                if (result == null || result.isEmpty()) {
                    Toast.makeText(context, "This repository has no plugins", Toast.LENGTH_SHORT).show();
                    return;
                }
                String[] labels = new String[result.size()];
                List<HypoGramPluginManager.PluginInfo> installed = HypoGramPluginManager.getInstalled(context);
                for (int i = 0; i < result.size(); i++) {
                    HypoGramPluginRepositoryManager.Candidate item = result.get(i);
                    String state = "Install";
                    for (HypoGramPluginManager.PluginInfo current : installed) {
                        if (current.id.equals(item.id)) {
                            state = current.version.equals(item.version) ? "Installed" : "Update available";
                            break;
                        }
                    }
                    labels[i] = item.name + "  ·  " + item.version + "  ·  " + state;
                }
                new AlertDialog.Builder(context)
                        .setTitle("Available plugins")
                        .setItems(labels, (dialog, which) -> confirmRemoteInstall(context, result.get(which)))
                        .setNegativeButton("Close", null)
                        .show();
            });
        }, "HypoGramCatalog").start();
    }

    private void confirmRemoteInstall(Context context, HypoGramPluginRepositoryManager.Candidate candidate) {
        if (candidate.apiVersion != HypoGramPluginManager.PLUGIN_API_VERSION) {
            Toast.makeText(context, "This plugin requires an incompatible HypoGram API", Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(context)
                .setTitle("Install / update " + candidate.name + "?")
                .setMessage("Version " + candidate.version + "\nThe ZIP SHA-256 and RSA publisher signature will be verified against this repository’s pinned key. New installs remain disabled. An already-enabled plugin will be reloaded after an update.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Install", (dialog, which) -> installRemote(context, candidate))
                .show();
    }

    private void installRemote(Context context, HypoGramPluginRepositoryManager.Candidate candidate) {
        Toast.makeText(context, "Downloading plugin…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String message;
            try {
                HypoGramPluginManager.PluginInfo plugin =
                        HypoGramPluginRepositoryManager.downloadAndInstall(context, candidate);
                message = plugin.isEnabled(context) ? "Updated and reloaded " + plugin.name + "." : "Installed " + plugin.name + " (disabled).";
            } catch (Exception e) {
                message = "Download failed: " + e.getMessage();
            }
            String result = message;
            AndroidUtilities.runOnUIThread(() -> {
                rebuild(context);
                Toast.makeText(context, result, Toast.LENGTH_LONG).show();
            });
        }, "HypoGramPluginDownload").start();
    }

    private void installRemote(Context context, String url, String sha256) {
        Toast.makeText(context, "Downloading plugin…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String message;
            try {
                HypoGramPluginManager.PluginInfo plugin =
                        HypoGramPluginRepositoryManager.downloadAndInstall(context, url, sha256);
                message = plugin.isEnabled(context) ? "Updated and reloaded " + plugin.name + "." : "Installed " + plugin.name + " (disabled).";
            } catch (Exception e) {
                message = "Download failed: " + e.getMessage();
            }
            String result = message;
            AndroidUtilities.runOnUIThread(() -> {
                rebuild(context);
                Toast.makeText(context, result, Toast.LENGTH_LONG).show();
            });
        }, "HypoGramPluginDownload").start();
    }

    private void showDirectUrlDialog(Context context) {
        EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setTextSize(14);
        input.setHint("https://example.com/plugin.zip");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        new AlertDialog.Builder(context)
                .setTitle("Install from HTTPS link")
                .setMessage("Use a direct ZIP URL. Telegram channel files can also be downloaded first and imported from ZIP. Direct links are not publisher-verified and execute only after you explicitly enable the imported plugin.")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Download", (dialog, which) ->
                        installRemote(context, input.getText().toString().trim(), ""))
                .show();
    }

    private TextView makeButton(Context context, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(14);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(Theme.getColor(Theme.key_featuredStickers_addButton));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), Theme.getColor(Theme.key_divider));
        view.setBackground(bg);
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    private void openArchivePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-python", "text/x-python", "text/plain"});
        startActivityForResult(intent, REQUEST_PLUGIN_ARCHIVE);
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode != REQUEST_PLUGIN_ARCHIVE || data == null || resultCode != android.app.Activity.RESULT_OK) {
            return;
        }
        Uri uri = data.getData();
        Context context = getParentActivity();
        if (uri == null || context == null) {
            return;
        }
        String displayName = uri.getLastPathSegment() == null ? "" : uri.getLastPathSegment();
        try (Cursor cursor = context.getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (nameIndex >= 0) {
                    displayName = cursor.getString(nameIndex);
                }
            }
        } catch (Exception ignored) {
        }
        final boolean isPythonFile = displayName != null
                && displayName.toLowerCase(java.util.Locale.US).endsWith(".py");
        new Thread(() -> {
            String resultMessage;
            try (InputStream input = context.getContentResolver().openInputStream(uri)) {
                HypoGramPluginManager.PluginInfo installed = isPythonFile
                        ? HypoGramPluginManager.installLegacyPythonFile(context, input)
                        : HypoGramPluginManager.install(context, input);
                resultMessage = "Installed " + installed.name + ". It remains disabled until you enable it.";
            } catch (Exception e) {
                resultMessage = "Plugin installation failed: " + e.getMessage();
            }
            String message = resultMessage;
            AndroidUtilities.runOnUIThread(() -> {
                if (content != null) {
                    rebuild(context);
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show();
            });
        }, "HypoGramPluginInstaller").start();
    }
}
