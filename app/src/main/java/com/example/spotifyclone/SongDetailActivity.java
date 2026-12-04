package com.example.spotifyclone;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.spotifyclone.manager.LibraryStore;
import com.example.spotifyclone.manager.PlayerManager;
import com.example.spotifyclone.model.CollectionRepository;
import com.example.spotifyclone.model.Song;
import com.example.spotifyclone.model.SongRepository;
import com.example.spotifyclone.util.AnimUtils;
import com.example.spotifyclone.util.ArtworkLoader;
import com.example.spotifyclone.util.CoverUtils;
import com.example.spotifyclone.util.ShareHelper;
import com.example.spotifyclone.util.TimeUtils;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import java.util.Locale;

/**
 * Screen 3: track metadata and credits. The Song arrives through an EXPLICIT intent
 * (Parcelable extra). The screen can start the player (explicit intent) and share the
 * song (IMPLICIT intent).
 */
public class SongDetailActivity extends AppCompatActivity {

    private LibraryStore store;
    private Song song;
    private MaterialButton btnLike;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        com.example.spotifyclone.util.ThemeManager.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_song_detail);

        song = Song.fromIntent(getIntent());
        if (song == null) {
            finish();
            return;
        }
        store = LibraryStore.get(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar_detail);
        toolbar.setNavigationOnClickListener(v -> finish());

        // Cover + gradient background that follow the song colours
        android.widget.ImageView cover = findViewById(R.id.img_detail_cover);
        CoverUtils.applyCover(cover, song, 10);
        ArtworkLoader.load(cover, song, R.drawable.ic_music_note);
        boolean darkMode = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        int baseBackground = ContextCompat.getColor(this, R.color.bg_primary);
        int[] detailColors = darkMode
                ? new int[]{CoverUtils.darken(song.getColorA(), 0.6f), baseBackground, baseBackground}
                : new int[]{baseBackground, baseBackground, baseBackground};
        findViewById(R.id.detail_root).setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, detailColors));

        ((TextView) findViewById(R.id.tv_detail_title)).setText(song.getTitle());
        ((TextView) findViewById(R.id.tv_detail_artist)).setText(song.getArtist());
        ((TextView) findViewById(R.id.tv_detail_album)).setText(song.getAlbum());
        ((TextView) findViewById(R.id.tv_detail_genre)).setText(CollectionRepository.genreLabel(this, song.getGenre()));
        ((TextView) findViewById(R.id.tv_detail_duration)).setText(
                song.getDurationMs() > 0 ? TimeUtils.format(song.getDurationMs()) : "--:--");
        ((TextView) findViewById(R.id.tv_detail_year)).setText(String.format(Locale.US, "%d", song.getYear()));
        ((TextView) findViewById(R.id.tv_detail_file)).setText(getString(R.string.file_fmt, song.getRawName()));

        buildCredits();

        MaterialButton btnPlay = findViewById(R.id.btn_detail_play);
        MaterialButton btnShare = findViewById(R.id.btn_detail_share);
        btnLike = findViewById(R.id.btn_detail_like);

        // Play -> start playback, then open the full player (EXPLICIT INTENT, slides up)
        btnPlay.setOnClickListener(v -> {
            PlayerManager.get(this).playSong(SongRepository.getAll(this), song);
            Intent intent = new Intent(this, PlayerActivity.class);
            intent.putExtra(Song.EXTRA_SONG, song);
            startActivity(intent);
            overridePendingTransition(R.anim.slide_up, 0);
        });

        // Share -> IMPLICIT INTENT (system chooser)
        btnShare.setOnClickListener(v -> ShareHelper.shareSong(this, song));

        btnLike.setOnClickListener(v -> {
            store.toggleLike(song.getId());
            updateLikeButton();
            AnimUtils.heartBounce(v);
        });

        AnimUtils.applyPressScale(btnPlay);
        AnimUtils.applyPressScale(btnShare);
        updateLikeButton();
    }

    private void updateLikeButton() {
        boolean liked = store.isLiked(song.getId());
        int color = ContextCompat.getColor(this, liked ? R.color.spotify_green : R.color.text_primary);
        btnLike.setText(liked ? R.string.liked : R.string.like);
        btnLike.setIconResource(liked ? R.drawable.ic_favorite : R.drawable.ic_favorite_border);
        btnLike.setIconTint(ColorStateList.valueOf(color));
    }

    // =====================================================================
    //  JAVA-BUILT UI (graded): the "Credits" rows are generated purely in Java and
    //  added to the EMPTY LinearLayout "credits_container" of activity_song_detail.xml.
    // =====================================================================
    private void buildCredits() {
        LinearLayout container = findViewById(R.id.credits_container);
        container.removeAllViews();
        addCredit(container, getString(R.string.credit_artist), song.getArtist());
        addCredit(container, getString(R.string.credit_writer), song.getWriter());
        addCredit(container, getString(R.string.credit_producer), song.getProducer());
        addCredit(container, getString(R.string.credit_genre), CollectionRepository.genreLabel(this, song.getGenre()));
        addCredit(container, getString(R.string.credit_album), song.getAlbum());
    }

    private void addCredit(LinearLayout container, String role, String name) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_chip);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = dp(8);
        row.setLayoutParams(rowLp);

        TextView tvRole = new TextView(this);
        tvRole.setText(role);
        tvRole.setTextSize(13);
        tvRole.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        tvRole.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvName = new TextView(this);
        tvName.setText(name);
        tvName.setTextSize(14);
        tvName.setTypeface(Typeface.DEFAULT_BOLD);
        tvName.setGravity(Gravity.END);
        tvName.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        tvName.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f));

        row.addView(tvRole);
        row.addView(tvName);
        container.addView(row);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** Slide back to the right when leaving (toolbar arrow or system Back). */
    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
    }
}
