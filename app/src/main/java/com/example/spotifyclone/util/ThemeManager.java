package com.example.spotifyclone.util;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/** Persists and applies Beatify's light/dark appearance choice. */
public final class ThemeManager {
    private static final String PREFERENCES = "beatify_theme_settings";
    private static final String KEY_NIGHT_MODE = "night_mode";

    private ThemeManager() { }

    public static void applySavedTheme(Context context) {
        int mode = preferences(context).getInt(KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_YES);
        if (AppCompatDelegate.getDefaultNightMode() != mode) {
            AppCompatDelegate.setDefaultNightMode(mode);
        }
    }

    public static boolean isDarkModeEnabled(Context context) {
        return preferences(context).getInt(KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_YES)
                == AppCompatDelegate.MODE_NIGHT_YES;
    }

    public static void setDarkModeEnabled(Context context, boolean enabled) {
        int mode = enabled ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO;
        preferences(context).edit().putInt(KEY_NIGHT_MODE, mode).apply();
        if (AppCompatDelegate.getDefaultNightMode() != mode) {
            AppCompatDelegate.setDefaultNightMode(mode);
        }
    }

    private static SharedPreferences preferences(Context context) {
        Context app = context.getApplicationContext();
        return (app == null ? context : app).getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }
}
