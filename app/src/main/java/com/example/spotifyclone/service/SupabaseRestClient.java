package com.example.spotifyclone.service;

import com.google.gson.JsonElement;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Shared REST transport; never uses the publishable key as a Bearer token. */
final class SupabaseRestClient {
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS).build();

    private SupabaseRestClient() { }

    static String execute(String method, String pathAndQuery, JsonElement payload,
                          String userAccessToken, String prefer) throws IOException {
        if (!SupabaseConfig.isConfigured()) throw new IOException("Supabase publishable key is not configured");
        HttpUrl url = HttpUrl.parse(SupabaseConfig.SUPABASE_URL + pathAndQuery);
        if (url == null) throw new IOException("Invalid Supabase URL");
        RequestBody body = payload == null ? null : RequestBody.create(payload.toString(), JSON);
        if (body == null && ("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method)))
            body = RequestBody.create("{}", JSON);
        Request.Builder builder = new Request.Builder().url(url).header("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .header("Accept", "application/json");
        if (body != null) builder.header("Content-Type", "application/json");
        if (prefer != null && !prefer.isEmpty()) builder.header("Prefer", prefer);
        if (userAccessToken != null && !userAccessToken.trim().isEmpty())
            builder.header("Authorization", "Bearer " + userAccessToken.trim());
        builder.method(method, body);
        try (Response response = CLIENT.newCall(builder.build()).execute()) {
            ResponseBody responseBody = response.body();
            String text = responseBody == null ? "" : responseBody.string();
            if (!response.isSuccessful()) {
                String detail = text.length() > 400 ? text.substring(0, 400) : text;
                throw new IOException("Supabase HTTP " + response.code() + (detail.isEmpty() ? "" : ": " + detail));
            }
            return text;
        }
    }

}
