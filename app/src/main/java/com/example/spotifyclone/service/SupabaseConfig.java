package com.example.spotifyclone.service;

/** Supabase REST configuration. Replace the publishable key with the project's sb_publishable key. */
public final class SupabaseConfig {
    public static final String SUPABASE_URL = "https://xtydsmpqnssshgzpfiqc.supabase.co";
    public static final String SUPABASE_ANON_KEY = "sb_publishable_kPmGP7-ogBbZr3lf89qQ8A_U-7WufLe";

    private SupabaseConfig() { }

    public static boolean isConfigured() {
        return !SUPABASE_ANON_KEY.startsWith("<") && SUPABASE_ANON_KEY.length() > 20;
    }
}
