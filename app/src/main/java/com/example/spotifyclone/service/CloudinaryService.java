package com.example.spotifyclone.service;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.util.Log;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Unsigned Cloudinary uploads using small OkHttp multipart requests and SAF-compatible URI copying. */
public final class CloudinaryService {
    private static final String TAG = "BeatifyCloudinary";
    private static final long MAX_UPLOAD_BYTES = 512L * 1024L * 1024L;
    private static final MediaType OCTET_STREAM = MediaType.parse("application/octet-stream");
    private static CloudinaryService instance;

    public interface Callback {
        void onSuccess(String secureUrl);
        void onError(String message);
    }

    private final Context appContext;
    private final ContentResolver resolver;
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(45, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(5, java.util.concurrent.TimeUnit.MINUTES)
            .callTimeout(6, java.util.concurrent.TimeUnit.MINUTES).build();

    private CloudinaryService(Context context) {
        Context app = context.getApplicationContext();
        appContext = app == null ? context : app;
        resolver = appContext.getContentResolver();
    }

    public static synchronized CloudinaryService get(Context context) {
        if (instance == null) {
            if (context == null) throw new IllegalArgumentException("Context is required");
            instance = new CloudinaryService(context);
        }
        return instance;
    }

    public void uploadImage(Uri uri, Callback callback) { upload(uri, true, callback); }
    public void uploadAudio(Uri uri, Callback callback) { upload(uri, false, callback); }

    private void upload(Uri uri, boolean image, Callback callback) {
        if (uri == null) { deliverError(callback, "Bạn chưa chọn tệp."); return; }
        executor.execute(() -> {
            File temporary = null;
            try {
                String displayName = queryDisplayName(uri);
                temporary = copyToCache(uri, image, displayName);
                String mime = safeMimeType(uri, image);
                RequestBody fileBody = RequestBody.create(temporary, mediaType(mime));
                MultipartBody requestBody = new MultipartBody.Builder().setType(MultipartBody.FORM)
                        .addFormDataPart("file", safeFileName(displayName, image), fileBody)
                        .addFormDataPart("upload_preset", CloudinaryConfig.UPLOAD_PRESET)
                        .addFormDataPart("folder", "beatify")
                        .build();
                Request request = new Request.Builder()
                        .url(image ? CloudinaryConfig.IMAGE_UPLOAD_URL : CloudinaryConfig.AUDIO_UPLOAD_URL)
                        .post(requestBody).header("Accept", "application/json").build();
                try (Response response = client.newCall(request).execute()) {
                    ResponseBody body = response.body();
                    String responseText = body == null ? "" : body.string();
                    if (!response.isSuccessful()) throw new IOException(cloudinaryError(responseText, response.code()));
                    JsonElement parsed = JsonParser.parseString(responseText);
                    String secureUrl = parsed.isJsonObject() && parsed.getAsJsonObject().has("secure_url")
                            ? parsed.getAsJsonObject().get("secure_url").getAsString() : "";
                    if (secureUrl.trim().isEmpty()) throw new IOException("Dịch vụ tải lên không trả về đường dẫn tệp hợp lệ.");
                    deliverSuccess(callback, secureUrl);
                }
            } catch (Exception e) {
                Log.w(TAG, "Upload failed", e);
                deliverError(callback, concise(e));
            } finally {
                if (temporary != null && temporary.exists() && !temporary.delete())
                    Log.d(TAG, "Temporary upload file will be cleaned by the OS cache manager.");
            }
        });
    }

    private File copyToCache(Uri uri, boolean image, String displayName) throws IOException {
        String extension = extension(displayName);
        if (extension.isEmpty()) extension = image ? ".jpg" : ".mp3";
        File target = File.createTempFile("beatify_upload_", extension, appContext.getCacheDir());
        long total = 0;
        try (InputStream input = resolver.openInputStream(uri);
             FileOutputStream output = new FileOutputStream(target)) {
            if (input == null) throw new IOException("Không thể mở tệp đã chọn.");
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > MAX_UPLOAD_BYTES) throw new IOException("Tệp vượt quá giới hạn tải lên 512 MB.");
                output.write(buffer, 0, read);
            }
            output.flush();
        } catch (Exception e) {
            if (target.exists()) target.delete();
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException("Không thể đọc tệp đã chọn.", e);
        }
        if (total == 0) { target.delete(); throw new IOException("Tệp đã chọn không có dữ liệu."); }
        return target;
    }

    private String queryDisplayName(Uri uri) {
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (RuntimeException e) { Log.d(TAG, "Could not read display name", e); }
        return "beatify_upload";
    }

    private String safeMimeType(Uri uri, boolean image) {
        try {
            String type = resolver.getType(uri);
            if (type != null && !type.trim().isEmpty()) return type;
        } catch (RuntimeException e) { Log.d(TAG, "Could not determine MIME type", e); }
        return image ? "image/jpeg" : "audio/mpeg";
    }

    private static MediaType mediaType(String mime) {
        try { return MediaType.parse(mime); } catch (RuntimeException ignored) { return OCTET_STREAM; }
    }
    private static String extension(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "";
        String ext = name.substring(dot).toLowerCase(Locale.ROOT).replaceAll("[^.a-z0-9]", "");
        return ext.length() <= 8 ? ext : "";
    }
    private static String safeFileName(String name, boolean image) {
        if (name == null || name.trim().isEmpty()) return image ? "cover.jpg" : "track.mp3";
        return name.replaceAll("[\\r\\n\\\"]", "_");
    }
    private static String cloudinaryError(String json, int status) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonElement error = root.get("error");
            if (error != null && error.isJsonObject() && error.getAsJsonObject().has("message"))
                return "Tải lên thất bại. Vui lòng kiểm tra tệp và thử lại.";
        } catch (RuntimeException ignored) { }
        return "Tải lên thất bại (mã " + status + "). Vui lòng kiểm tra cấu hình tải lên và thử lại.";
    }
    private static String concise(Exception e) {
        String message = e.getMessage();
        if (message != null && (message.startsWith("Không thể") || message.startsWith("Tệp ")
                || message.startsWith("Dịch vụ tải lên") || message.startsWith("Tải lên thất bại"))) {
            return message.length() > 220 ? message.substring(0, 220) : message;
        }
        return "Tải lên thất bại. Hãy kiểm tra kết nối mạng và thử lại.";
    }
    private void deliverSuccess(Callback callback, String url) {
        if (callback != null) main.post(() -> { try { callback.onSuccess(url); } catch (RuntimeException e) { Log.w(TAG, "Upload callback failed", e); } });
    }
    private void deliverError(Callback callback, String message) {
        if (callback != null) main.post(() -> { try { callback.onError(message); } catch (RuntimeException e) { Log.w(TAG, "Upload callback failed", e); } });
    }
}
