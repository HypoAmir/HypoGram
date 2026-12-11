package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.HypoGramThemeManager;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

public class HypoGramThemesActivity extends BaseFragment {

    private LinearLayout themesContainer;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle("HypoGram themes");
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        ScrollView scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        themesContainer = new LinearLayout(context);
        themesContainer.setOrientation(LinearLayout.VERTICAL);
        themesContainer.setPadding(dp(16), dp(18), dp(16), dp(28));
        scrollView.addView(themesContainer, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        TextView intro = new TextView(context);
        intro.setText("Choose the visual style of HypoGram. Your chats and account data stay unchanged.");
        intro.setTextSize(14);
        intro.setLineSpacing(dp(3), 1f);
        intro.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        themesContainer.addView(intro, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 0, 0, 18));

        rebuildThemeCards(context);
        fragmentView = scrollView;
        return fragmentView;
    }


    private int[] getPreviewColors(String themeId) {
        if (HypoGramThemeManager.CYBERPUNK.equals(themeId)) {
            return new int[] {0xff281238, 0xff150d22};
        } else if (HypoGramThemeManager.ROYAL.equals(themeId)) {
            return new int[] {0xff302642, 0xff19142a};
        } else if (HypoGramThemeManager.PURE_LIGHT.equals(themeId)) {
            return new int[] {0xffffffff, 0xffe9eef4};
        } else if (HypoGramThemeManager.AURORA.equals(themeId)) {
            return new int[] {0xff20394a, 0xff111f32};
        } else if (HypoGramThemeManager.MINIMAL_DARK.equals(themeId)) {
            return new int[] {0xff303030, 0xff1b1b1b};
        }
        return new int[] {0xff263a49, 0xff172431};
    }

    private int withAlpha(int color, int alpha) {
        return (color & 0x00ffffff) | (alpha << 24);
    }

    private void rebuildThemeCards(Context context) {
        if (themesContainer == null) {
            return;
        }
        while (themesContainer.getChildCount() > 1) {
            themesContainer.removeViewAt(1);
        }
        String selected = HypoGramThemeManager.getSelectedTheme(context);
        for (HypoGramThemeManager.ThemeOption option : HypoGramThemeManager.getThemes()) {
            boolean active = option.id.equals(selected);
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(16), dp(14), dp(16), dp(14));
            GradientDrawable background;
            boolean liquidGlass = HypoGramThemeManager.LIQUID_GLASS.equals(option.id);
            if (liquidGlass) {
                int[] glassColors = active
                        ? new int[] {0xe6335263, 0xc91b2b39, 0xb8172632}
                        : new int[] {0xb82b4050, 0x9e1b2b38, 0x8815222d};
                background = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM, glassColors);
                background.setCornerRadius(dp(18));
                background.setStroke(dp(active ? 1.5f : 1), active
                        ? 0xcc83dce8 : 0x665f8496);
                card.setElevation(dp(active ? 7 : 3));
            } else {
                int[] previewColors = getPreviewColors(option.id);
                background = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM, previewColors);
                background.setCornerRadius(dp(16));
                background.setStroke(dp(active ? 2 : 1), active
                        ? Theme.getColor(Theme.key_featuredStickers_addButton)
                        : withAlpha(previewColors[previewColors.length - 1], 0x66));
                card.setElevation(dp(active ? 4 : 2));
            }
            card.setBackground(background);
            card.setClickable(true);
            card.setFocusable(true);

            TextView title = new TextView(context);
            title.setText(option.title + (active ? "  ✓" : ""));
            title.setTextSize(16);
            title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
            title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            card.addView(title, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            TextView description = new TextView(context);
            description.setText(option.description);
            description.setTextSize(13);
            description.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            card.addView(description, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 5, 0, 0));

            themesContainer.addView(card, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 0, 0, 10));
            card.setOnClickListener(v -> {
                if (HypoGramThemeManager.setSelectedTheme(context, option.id)) {
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewTheme, false, true, true);
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.needCheckSystemBarColors);
                    rebuildThemeCards(context);
                }
            });
        }
    }
}
