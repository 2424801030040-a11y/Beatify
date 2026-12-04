package com.example.spotifyclone.manager;

import android.content.Context;
import android.content.SharedPreferences;

/** Persists the Supabase Auth session independently from the offline music library. */
public final class SessionManager {
    private static final String PREFS = "beatify_auth_session";
    private static final String ACCESS = "access_token";
    private static final String REFRESH = "refresh_token";
    private static final String USER_ID = "user_id";
    private static final String EMAIL = "email";
    private static final String DISPLAY_NAME = "display_name";
    private static final String AVATAR_URL = "avatar_url";
    private static SessionManager instance;

    private final SharedPreferences prefs;

    private SessionManager(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized SessionManager get(Context context) {
        if (instance == null) {
            if (context == null) throw new IllegalArgumentException("Context is required");
            Context app = context.getApplicationContext();
            instance = new SessionManager(app == null ? context : app);
        }
        return instance;
    }

    public synchronized void saveSession(String accessToken, String refreshToken, String userId,
                                          String email, String displayName) {
        try {
            prefs.edit().putString(ACCESS, clean(accessToken)).putString(REFRESH, clean(refreshToken))
                    .putString(USER_ID, clean(userId)).putString(EMAIL, clean(email))
                    .putString(DISPLAY_NAME, clean(displayName)).apply();
        } catch (RuntimeException ignored) { }
    }

    public synchronized boolean isLoggedIn() {
        return !getAccessToken().isEmpty() && !getUserId().isEmpty();
    }

    public synchronized String getAccessToken() { return safe(ACCESS); }
    public synchronized String getRefreshToken() { return safe(REFRESH); }
    public synchronized String getUserId() { return safe(USER_ID); }
    public synchronized String getEmail() { return safe(EMAIL); }
    public synchronized String getDisplayName() { return safe(DISPLAY_NAME); }
    public synchronized String getAvatarUrl() { return safe(AVATAR_URL); }

    public synchronized void setAvatarUrl(String avatarUrl) {
        try { prefs.edit().putString(AVATAR_URL, clean(avatarUrl)).apply(); }
        catch (RuntimeException ignored) { }
    }

    public synchronized void setDisplayName(String displayName) {
        try { prefs.edit().putString(DISPLAY_NAME, clean(displayName)).apply(); }
        catch (RuntimeException ignored) { }
    }

    public synchronized void clearSession() {
        try { prefs.edit().clear().apply(); } catch (RuntimeException ignored) { }
    }

    private String safe(String key) {
        try { return clean(prefs.getString(key, "")); }
        catch (RuntimeException ignored) { return ""; }
    }

    private static String clean(String value) { return value == null ? "" : value.trim(); }
}
