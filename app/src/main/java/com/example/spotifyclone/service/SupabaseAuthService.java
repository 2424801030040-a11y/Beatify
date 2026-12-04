package com.example.spotifyclone.service;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.spotifyclone.manager.LibraryStore;
import com.example.spotifyclone.manager.SessionManager;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Supabase Auth REST API calls. Network work is off-main; callbacks return on main. */
public final class SupabaseAuthService {
    private static final String TAG = "BeatifySupabaseAuth";
    private static SupabaseAuthService instance;

    public static final class Result {
        public final boolean success;
        public final boolean verificationRequired;
        public final String message;
        public Result(boolean success, boolean verificationRequired, String message) {
            this.success = success; this.verificationRequired = verificationRequired; this.message = message;
        }
    }
    public interface Callback { void onComplete(Result result); }

    private final Context appContext;
    private final SessionManager session;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private SupabaseAuthService(Context context) {
        Context app = context.getApplicationContext(); appContext = app == null ? context : app;
        session = SessionManager.get(appContext);
    }
    public static synchronized SupabaseAuthService get(Context context) {
        if (instance == null) {
            if (context == null) throw new IllegalArgumentException("Context is required");
            instance = new SupabaseAuthService(context);
        }
        return instance;
    }

    public void signUp(String email, String password, String displayName, Callback callback) {
        executor.execute(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("email", email.trim()); payload.addProperty("password", password);
                JsonObject data = new JsonObject(); data.addProperty("display_name", displayName.trim());
                payload.add("data", data);
                JsonObject response = parse(SupabaseRestClient.execute("POST", "/auth/v1/signup",
                        payload, null, null));
                JsonObject user = child(response, "user");
                if (user == null && response.has("id")) user = response;
                String access = text(response, "access_token"), refresh = text(response, "refresh_token");
                String userId = user == null ? "" : text(user, "id");
                String userEmail = user == null ? email.trim() : fallback(text(user, "email"), email.trim());
                if (!access.isEmpty() && !userId.isEmpty()) {
                    session.saveSession(access, refresh, userId, userEmail, displayName.trim());
                    SupabaseDatabaseService db = SupabaseDatabaseService.get(appContext);
                    db.upsertProfile(displayName);
                    db.syncLibrary(LibraryStore.get(appContext), null);
                    deliver(callback, new Result(true, false, "Đã tạo tài khoản và đăng nhập thành công."));
                } else if (!userId.isEmpty()) {
                    deliver(callback, new Result(false, true,
                            "Hãy xác minh email trước khi đăng nhập. Vui lòng kiểm tra hộp thư để mở liên kết xác nhận."));
                } else {
                    deliver(callback, new Result(false, false, "Không thể hoàn tất đăng ký. Vui lòng thử lại."));
                }
            } catch (Exception e) {
                Log.w(TAG, "Sign up failed", e);
                deliver(callback, new Result(false, false, concise(e)));
            }
        });
    }

    public void signIn(String email, String password, Callback callback) {
        executor.execute(() -> {
            try {
                JsonObject payload = new JsonObject(); payload.addProperty("email", email.trim());
                payload.addProperty("password", password);
                JsonObject response = parse(SupabaseRestClient.execute("POST",
                        "/auth/v1/token?grant_type=password", payload, null, null));
                JsonObject user = child(response, "user");
                String access = text(response, "access_token");
                String userId = user == null ? "" : text(user, "id");
                if (access.isEmpty() || userId.isEmpty()) throw new IllegalStateException("Không nhận được phiên đăng nhập hợp lệ.");
                String displayName = user == null ? "" : text(child(user, "user_metadata"), "display_name");
                session.saveSession(access, text(response, "refresh_token"), userId,
                        fallback(text(user, "email"), email.trim()), displayName);
                SupabaseDatabaseService db = SupabaseDatabaseService.get(appContext);
                db.fetchOrUpsertProfile(displayName);
                db.syncLibrary(LibraryStore.get(appContext), null);
                deliver(callback, new Result(true, false, "Đăng nhập thành công."));
            } catch (Exception e) {
                Log.w(TAG, "Sign in failed", e);
                deliver(callback, new Result(false, false, concise(e)));
            }
        });
    }

    public void signOut(Callback callback) {
        executor.execute(() -> {
            String message = "Đã đăng xuất.";
            try {
                if (!session.getAccessToken().isEmpty()) {
                    SupabaseRestClient.execute("POST", "/auth/v1/logout", null,
                            session.getAccessToken(), null);
                }
            } catch (Exception e) {
                Log.w(TAG, "Remote sign out failed; clearing local session", e);
                message = "Đã đăng xuất trên thiết bị này. Không thể kết nối đến máy chủ.";
            } finally {
                session.clearSession();
            }
            deliver(callback, new Result(true, false, message));
        });
    }

    public void updatePassword(String password, Callback callback) {
        executor.execute(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("password", password);
                SupabaseRestClient.execute("PUT", "/auth/v1/user", payload, session.getAccessToken(), null);
                deliver(callback, new Result(true, false, "Đã cập nhật mật khẩu."));
            } catch (Exception e) {
                Log.w(TAG, "Password update failed", e);
                deliver(callback, new Result(false, false, "Không thể đổi mật khẩu. Hãy kiểm tra kết nối và thử lại."));
            }
        });
    }

    private void deliver(Callback callback, Result result) {
        if (callback != null) main.post(() -> { try { callback.onComplete(result); } catch (RuntimeException ignored) { } });
    }
    private static JsonObject parse(String json) {
        JsonElement element = JsonParser.parseString(json);
        if (!element.isJsonObject()) throw new IllegalStateException("Phản hồi từ dịch vụ tài khoản không hợp lệ.");
        return element.getAsJsonObject();
    }
    private static JsonObject child(JsonObject object, String key) {
        if (object == null || !object.has(key) || !object.get(key).isJsonObject()) return null;
        return object.getAsJsonObject(key);
    }
    private static String text(JsonObject object, String key) {
        try { return object == null || !object.has(key) || object.get(key).isJsonNull() ? "" : object.get(key).getAsString(); }
        catch (RuntimeException ignored) { return ""; }
    }
    private static String fallback(String value, String fallback) { return value == null || value.isEmpty() ? fallback : value; }
    private static String concise(Exception error) {
        String message = error.getMessage();
        return "Không thể kết nối dịch vụ tài khoản. Hãy kiểm tra mạng và thử lại.";
    }
}
