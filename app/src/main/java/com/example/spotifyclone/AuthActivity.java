package com.example.spotifyclone;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import android.app.ProgressDialog;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.example.spotifyclone.manager.SessionManager;
import com.example.spotifyclone.manager.LibraryStore;
import com.example.spotifyclone.model.Song;
import com.example.spotifyclone.model.SongRepository;
import com.example.spotifyclone.service.SupabaseAuthService;
import com.example.spotifyclone.service.SupabaseConfig;
import com.example.spotifyclone.service.CloudinaryService;
import com.example.spotifyclone.service.SupabaseDatabaseService;
import com.example.spotifyclone.util.ArtworkLoader;
import com.example.spotifyclone.util.ThemeManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.io.File;

/** Small sign-in/sign-up/profile screen. Guest playback remains available offline. */
public final class AuthActivity extends AppCompatActivity {
    private EditText displayName;
    private EditText email;
    private EditText password;
    private TextView title;
    private TextView subtitle;
    private TextView profileName;
    private TextView profileEmail;
    private TextView likedCount;
    private TextView playlistsCount;
    private TextView uploadsCount;
    private View avatarGroup;
    private View profileNameRow;
    private View statsCard;
    private ImageView profileAvatar;
    private MaterialButton signIn;
    private MaterialButton signUp;
    private MaterialButton signOut;
    private MaterialButton guest;
    private MaterialButton sync;
    private MaterialButton changePassword;
    private MaterialButton clearCache;
    private View editName;
    private ActivityResultLauncher<String> avatarPicker;

    @Override protected void onCreate(Bundle state) {
        com.example.spotifyclone.util.ThemeManager.applySavedTheme(this);
        super.onCreate(state);
        avatarPicker = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null) uploadAvatar(uri);
        });
        setContentView(R.layout.activity_auth);
        title = findViewById(R.id.auth_title);
        subtitle = findViewById(R.id.auth_subtitle);
        profileName = findViewById(R.id.auth_profile_name);
        profileEmail = findViewById(R.id.auth_profile_email);
        likedCount = findViewById(R.id.auth_stat_liked_count);
        playlistsCount = findViewById(R.id.auth_stat_playlists_count);
        uploadsCount = findViewById(R.id.auth_stat_uploads_count);
        avatarGroup = findViewById(R.id.auth_profile_avatar_group);
        profileNameRow = findViewById(R.id.auth_profile_name_row);
        statsCard = findViewById(R.id.auth_stats);
        profileAvatar = findViewById(R.id.auth_profile_avatar);
        displayName = findViewById(R.id.auth_display_name);
        email = findViewById(R.id.auth_email);
        password = findViewById(R.id.auth_password);
        signIn = findViewById(R.id.auth_sign_in);
        signUp = findViewById(R.id.auth_sign_up);
        signOut = findViewById(R.id.auth_sign_out);
        guest = findViewById(R.id.auth_guest);
        sync = findViewById(R.id.auth_sync);
        changePassword = findViewById(R.id.auth_change_password);
        clearCache = findViewById(R.id.auth_clear_cache);
        editName = findViewById(R.id.auth_edit_name);
        SwitchMaterial darkModeSwitch = findViewById(R.id.auth_dark_mode_switch);
        darkModeSwitch.setChecked(ThemeManager.isDarkModeEnabled(this));
        darkModeSwitch.setOnCheckedChangeListener((button, enabled) ->
                ThemeManager.setDarkModeEnabled(this, enabled));

        signIn.setOnClickListener(v -> submit(false));
        signUp.setOnClickListener(v -> submit(true));
        signOut.setOnClickListener(v -> {
            setBusy(true);
            SupabaseAuthService.get(this).signOut(result -> {
                setBusy(false);
                Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show();
                showSignedOut();
            });
        });
        guest.setOnClickListener(v -> finish());
        profileAvatar.setOnClickListener(v -> avatarPicker.launch("image/*"));
        editName.setOnClickListener(v -> showEditNameDialog());
        sync.setOnClickListener(v -> syncLibrary());
        changePassword.setOnClickListener(v -> showChangePasswordDialog());
        clearCache.setOnClickListener(v -> confirmClearCache());
        showSession();
        if (!SupabaseConfig.isConfigured()) {
            Toast.makeText(this, R.string.auth_config_missing,
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (profileName != null && SessionManager.get(this).isLoggedIn()) {
            showSession();
            refreshStats();
        }
    }

    private void showSession() {
        SessionManager session = SessionManager.get(this);
        if (!session.isLoggedIn()) { showSignedOut(); return; }
        title.setText(R.string.auth_account_title);
        subtitle.setText(R.string.auth_signed_in_subtitle);
        profileName.setText(session.getDisplayName().isEmpty() ? getString(R.string.auth_profile_fallback) : session.getDisplayName());
        profileEmail.setText(session.getEmail());
        avatarGroup.setVisibility(View.VISIBLE);
        profileNameRow.setVisibility(View.VISIBLE);
        statsCard.setVisibility(View.VISIBLE);
        sync.setVisibility(View.VISIBLE);
        changePassword.setVisibility(View.VISIBLE);
        clearCache.setVisibility(View.VISIBLE);
        refreshStats();
        profileAvatar.setVisibility(View.VISIBLE);
        ArtworkLoader.loadUrl(profileAvatar, session.getAvatarUrl(), R.drawable.ic_music_note);
        profileEmail.setVisibility(View.VISIBLE);
        displayName.setVisibility(View.GONE);
        email.setVisibility(View.GONE);
        password.setVisibility(View.GONE);
        signIn.setVisibility(View.GONE);
        signUp.setVisibility(View.GONE);
        signOut.setVisibility(View.VISIBLE);
        guest.setText(R.string.auth_done);
        guest.setVisibility(View.VISIBLE);
    }

    private void showSignedOut() {
        title.setText(R.string.auth_account);
        subtitle.setText(R.string.auth_signed_out_subtitle);
        profileName.setVisibility(View.GONE);
        profileEmail.setVisibility(View.GONE);
        profileAvatar.setVisibility(View.GONE);
        avatarGroup.setVisibility(View.GONE);
        profileNameRow.setVisibility(View.GONE);
        statsCard.setVisibility(View.GONE);
        sync.setVisibility(View.GONE);
        changePassword.setVisibility(View.GONE);
        clearCache.setVisibility(View.GONE);
        displayName.setVisibility(View.VISIBLE);
        email.setVisibility(View.VISIBLE);
        password.setVisibility(View.VISIBLE);
        signIn.setVisibility(View.VISIBLE);
        signUp.setVisibility(View.VISIBLE);
        signOut.setVisibility(View.GONE);
        guest.setText(R.string.auth_guest);
        guest.setVisibility(View.VISIBLE);
    }

    private void submit(boolean creating) {
        String address = email.getText().toString().trim();
        String pass = password.getText().toString();
        String name = displayName.getText().toString().trim();
        if (TextUtils.isEmpty(address) || TextUtils.isEmpty(pass) || (creating && TextUtils.isEmpty(name))) {
            Toast.makeText(this, creating ? R.string.auth_name_email_password_required : R.string.auth_email_password_required,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (!SupabaseConfig.isConfigured()) {
            Toast.makeText(this, R.string.auth_key_missing, Toast.LENGTH_LONG).show();
            return;
        }
        setBusy(true);
        SupabaseAuthService.Callback callback = result -> {
            setBusy(false);
            Toast.makeText(this, result.message, result.success || result.verificationRequired
                    ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
            if (result.success) finish();
        };
        if (creating) SupabaseAuthService.get(this).signUp(address, pass, name, callback);
        else SupabaseAuthService.get(this).signIn(address, pass, callback);
    }

    private void setBusy(boolean value) {
        signIn.setEnabled(!value);
        signUp.setEnabled(!value);
        signOut.setEnabled(!value);
        guest.setEnabled(!value);
        if (value) subtitle.setText(R.string.auth_connecting);
        else if (!SessionManager.get(this).isLoggedIn())
            subtitle.setText(R.string.auth_signed_out_subtitle);
    }

    private void uploadAvatar(android.net.Uri uri) {
        ProgressDialog progress = ProgressDialog.show(this, null, getString(R.string.auth_upload_photo), true, false);
        CloudinaryService.get(this).uploadImage(uri, new CloudinaryService.Callback() {
            @Override public void onSuccess(String secureUrl) {
                progress.dismiss();
                SessionManager.get(AuthActivity.this).setAvatarUrl(secureUrl);
                ArtworkLoader.loadUrl(profileAvatar, secureUrl, R.drawable.ic_music_note);
                SupabaseDatabaseService.get(AuthActivity.this).updateProfileAvatar(secureUrl);
                Toast.makeText(AuthActivity.this, R.string.auth_photo_updated, Toast.LENGTH_SHORT).show();
            }
            @Override public void onError(String message) {
                progress.dismiss();
                Toast.makeText(AuthActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void refreshStats() {
        if (likedCount == null || !SessionManager.get(this).isLoggedIn()) return;
        LibraryStore store = LibraryStore.get(this);
        likedCount.setText(String.valueOf(store.getLikedIds().size()));
        playlistsCount.setText(String.valueOf(store.getPlaylists().size()));
        java.util.Set<Long> uploadedIds = new java.util.HashSet<>();
        for (Song song : SongRepository.getAllIncludingRemote(this)) {
            if (song != null && "cloudinary".equals(song.getSource())) uploadedIds.add(song.getId());
        }
        uploadsCount.setText(String.valueOf(uploadedIds.size()));
    }

    private void showEditNameDialog() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(R.string.auth_new_display_name);
        input.setText(SessionManager.get(this).getDisplayName());
        input.setSelectAllOnFocus(true);
        LinearLayout container = dialogFields(input);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.auth_edit_display_name)
                .setView(container)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    if (TextUtils.isEmpty(name)) {
                        Toast.makeText(this, R.string.auth_display_name_required, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    SupabaseDatabaseService.get(this).updateProfileDisplayName(name, success -> {
                        if (success) {
                            SessionManager.get(this).setDisplayName(name);
                            profileName.setText(name);
                            Toast.makeText(this, R.string.auth_display_name_updated, Toast.LENGTH_SHORT).show();
                        } else Toast.makeText(this, R.string.auth_display_name_update_failed, Toast.LENGTH_LONG).show();
                    });
                }).show();
    }

    private void showChangePasswordDialog() {
        EditText newPassword = new EditText(this);
        newPassword.setSingleLine(true);
        newPassword.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        newPassword.setHint(R.string.auth_new_password);
        EditText confirmPassword = new EditText(this);
        confirmPassword.setSingleLine(true);
        confirmPassword.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        confirmPassword.setHint(R.string.auth_confirm_new_password);
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.addView(newPassword, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));
        fields.addView(confirmPassword, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout padded = dialogFields(fields);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.auth_change_password)
                .setView(padded)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    String first = newPassword.getText().toString();
                    String second = confirmPassword.getText().toString();
                    if (first.length() < 6) {
                        Toast.makeText(this, R.string.auth_password_min_length, Toast.LENGTH_SHORT).show();
                    } else if (!first.equals(second)) {
                        Toast.makeText(this, R.string.auth_password_mismatch, Toast.LENGTH_SHORT).show();
                    } else {
                        setAccountActionsEnabled(false);
                        SupabaseAuthService.get(this).updatePassword(first, result -> {
                            setAccountActionsEnabled(true);
                            Toast.makeText(this, result.message, result.success ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
                        });
                    }
                }).show();
    }

    private LinearLayout dialogFields(View child) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setPadding(dp(24), dp(4), dp(24), dp(4));
        wrapper.addView(child, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrapper;
    }

    private void syncLibrary() {
        ProgressDialog progress = ProgressDialog.show(this, null, getString(R.string.auth_syncing), true, false);
        SupabaseDatabaseService.get(this).syncLibrary(LibraryStore.get(this), success -> {
            dismissProgress(progress);
            refreshStats();
            Toast.makeText(this, success ? R.string.auth_sync_success : R.string.auth_sync_failed,
                    success ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
        });
    }

    private void confirmClearCache() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.auth_clear_cache)
                .setMessage(R.string.auth_clear_cache_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    LibraryStore.get(this).clearLyricsCache();
                    File cacheDir = getCacheDir();
                    File[] files = cacheDir == null ? null : cacheDir.listFiles();
                    if (files != null) for (File file : files) {
                        if (file.isFile() && file.getName().startsWith("beatify_upload_")) {
                            try { file.delete(); } catch (RuntimeException ignored) { }
                        }
                    }
                    Toast.makeText(this, R.string.auth_cache_cleared, Toast.LENGTH_SHORT).show();
                }).show();
    }

    private void setAccountActionsEnabled(boolean enabled) {
        sync.setEnabled(enabled);
        changePassword.setEnabled(enabled);
        clearCache.setEnabled(enabled);
        editName.setEnabled(enabled);
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private static void dismissProgress(ProgressDialog progress) {
        try { if (progress != null && progress.isShowing()) progress.dismiss(); }
        catch (RuntimeException ignored) { }
    }
}
