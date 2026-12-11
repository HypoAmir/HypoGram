/*
 * HypoGram theme registry.
 *
 * Keeps HypoGram's presentation choice separate from Telegram's account,
 * MTProto, dialogs, messages and storage state.
 */
package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class HypoGramThemeManager {

    public static final String LIQUID_GLASS = "liquid_glass";
    public static final String MINIMAL_DARK = "minimal_dark";
    public static final String CYBERPUNK = "cyberpunk";
    public static final String ROYAL = "royal";
    public static final String PURE_LIGHT = "pure_light";
    public static final String AURORA = "aurora";

    private static final String PREFS_NAME = "hypogram_theme_settings";
    private static final String KEY_SELECTED_THEME = "selected_theme";
    public static final String DEFAULT_THEME = MINIMAL_DARK;
    private static volatile String cachedSelectedTheme;

    public static final class ThemeOption {
        public final String id;
        public final String title;
        public final String description;

        private ThemeOption(String id, String title, String description) {
            this.id = id;
            this.title = title;
            this.description = description;
        }
    }

    private static final List<ThemeOption> THEMES = Collections.unmodifiableList(Arrays.asList(
            new ThemeOption(LIQUID_GLASS, "Liquid Glass", "Translucent surfaces, depth and fluid motion"),
            new ThemeOption(MINIMAL_DARK, "Minimal Dark", "Fast, clean and high-contrast dark interface"),
            new ThemeOption(CYBERPUNK, "Cyberpunk", "Angular surfaces and vivid neon accents"),
            new ThemeOption(ROYAL, "Royal", "Deep jewel tones and elegant editorial styling"),
            new ThemeOption(PURE_LIGHT, "Pure Light", "Bright neutral surfaces and clear hierarchy"),
            new ThemeOption(AURORA, "Aurora", "Soft gradients and cool luminous accents")
    ));

    private HypoGramThemeManager() {
    }

    public static List<ThemeOption> getThemes() {
        return THEMES;
    }

    public static boolean isValidTheme(String themeId) {
        if (themeId == null) {
            return false;
        }
        for (ThemeOption theme : THEMES) {
            if (theme.id.equals(themeId)) {
                return true;
            }
        }
        return false;
    }

    public static String getSelectedTheme(Context context) {
        String selected = cachedSelectedTheme;
        if (selected == null) {
            synchronized (HypoGramThemeManager.class) {
                selected = cachedSelectedTheme;
                if (selected == null) {
                    SharedPreferences preferences = getPreferences(context);
                    selected = preferences.getString(KEY_SELECTED_THEME, DEFAULT_THEME);
                    cachedSelectedTheme = isValidTheme(selected) ? selected : DEFAULT_THEME;
                    selected = cachedSelectedTheme;
                }
            }
        }
        return selected;
    }

    public static boolean setSelectedTheme(Context context, String themeId) {
        if (!isValidTheme(themeId)) {
            return false;
        }
        boolean saved = getPreferences(context).edit()
                .putString(KEY_SELECTED_THEME, themeId)
                .commit();
        if (saved) {
            cachedSelectedTheme = themeId;
        }
        return saved;
    }

    private static SharedPreferences getPreferences(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
