package com.example.spotifyclone;

import android.app.Application;

import com.example.spotifyclone.util.ThemeManager;

/** Applies the saved appearance before the launcher activity is created. */
public final class BeatifyApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        ThemeManager.applySavedTheme(this);
    }
}
