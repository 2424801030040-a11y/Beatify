package com.example.spotifyclone;

import android.content.Intent;
import android.app.ProgressDialog;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Menu;
import android.view.MenuItem;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.database.Cursor;
import android.provider.OpenableColumns;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SearchView;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.spotifyclone.adapter.CollectionAdapter;
import com.example.spotifyclone.adapter.SongAdapter;
import com.example.spotifyclone.manager.LibraryStore;
import com.example.spotifyclone.manager.PlayerManager;
import com.example.spotifyclone.manager.SessionManager;
import com.example.spotifyclone.model.CollectionRepository;
import com.example.spotifyclone.model.MusicCollection;
import com.example.spotifyclone.model.Playlist;
import com.example.spotifyclone.model.Song;
import com.example.spotifyclone.model.SongRepository;
import com.example.spotifyclone.service.MusicApiService;
import com.example.spotifyclone.service.CloudinaryService;
import com.example.spotifyclone.service.SupabaseDatabaseService;
import com.example.spotifyclone.util.AnimUtils;
import com.example.spotifyclone.util.ArtworkLoader;
import com.example.spotifyclone.util.CoverUtils;
import com.example.spotifyclone.util.ShareHelper;
import com.example.spotifyclone.util.TimeUtils;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * Screen 1: hosts the Home / Search / Your Library tabs and the persistent Mini-Player.
 *
 * Where to find the graded items:
 *  - OPTIONS MENU + SUBMENU (Sort Tracks) .... onCreateOptionsMenu() / onOptionsItemSelected()
 *  - CONTEXT MENU (long click) ............... created in SongAdapter, handled in onContextItemSelected()
 *  - BOTTOM NAVIGATION ....................... setupBottomNav()
 *  - JAVA-BUILT UI (library filter chips) .... buildLibraryChips()
 *  - EXPLICIT INTENTS ........................ openPlayer() / openDetail()
 *  - IMPLICIT INTENT (share) ................. ShareHelper.shareSong()
 *  - AlertDialogs ............................ showCreatePlaylistDialog() / showAddToPlaylistDialog()
 */
public class MainActivity extends AppCompatActivity
        implements SongAdapter.Listener, CollectionAdapter.Listener, LibraryStore.Listener {

    private static final int TAB_HOME = 0;
    private static final int TAB_SEARCH = 1;
    private static final int TAB_LIBRARY = 2;

    private static final int SORT_DEFAULT = 0;
    private static final int SORT_TITLE = 1;
    private static final int SORT_ARTIST = 2;
    private static final int SORT_DURATION = 3;

    private static final int FILTER_PLAYLISTS = 0;
    private static final int FILTER_SONGS = 1;
    private static final int FILTER_ARTISTS = 2;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

    private PlayerManager player;
    private LibraryStore store;
    private List<Song> allSongs;
    private List<Song> onlineChart = new ArrayList<>();
    private MusicCollection onlineMadeForYou;
    private MusicCollection openOnlineCollection;
    private MusicApiService musicApi;

    private int currentTab = TAB_HOME;
    private int sortMode = SORT_DEFAULT;
    private int libraryFilter = FILTER_PLAYLISTS;
    private String searchQuery = "";
    private String searchCategory = null;
    private int openKind = -1;           // collection opened inside the Library tab
    private String openKey = null;
    private Song contextSong;            // song that was long-pressed
    private String activeRemoteSearchKey;
    private String completedRemoteSearchKey;
    private int remoteSearchGeneration;
    private Runnable remoteSearchRunnable;

    // views
    private MaterialToolbar toolbar;
    private View homePanel;
    private View searchPanel;
    private View libraryPanel;
    private BottomNavigationView bottomNav;

    private TextView tvGreeting;
    private SearchView searchView;
    private View searchHeader;
    private TextView tvSearchTitle;
    private TextView tvBrowseTitle;
    private RecyclerView rvCategories;
    private RecyclerView rvSearchResults;
    private TextView tvSearchEmpty;

    private View libraryChipsScroll;
    private LinearLayout libraryChips;
    private View collectionHeader;
    private TextView tvCollectionTitle;
    private TextView tvCollectionSubtitle;
    private RecyclerView rvLibraryCollections;
    private RecyclerView rvLibrarySongs;
    private TextView tvLibraryEmpty;
    private FloatingActionButton fabCreate;

    private CardView miniPlayer;
    private ShapeableImageView miniArt;
    private TextView tvMiniTitle;
    private TextView tvMiniArtist;
    private ImageButton btnMiniLike;
    private ImageButton btnMiniPlay;
    private LinearProgressIndicator miniProgress;
    private View btnCollectionCover;
    private android.widget.ImageView imgCollectionCover;
    private com.google.android.material.button.MaterialButton btnUploadTrack;
    private ActivityResultLauncher<String> playlistCoverPicker;
    private ActivityResultLauncher<String> audioPicker;

    // adapters
    private CollectionAdapter quickAdapter;
    private CollectionAdapter madeForYouAdapter;
    private CollectionAdapter categoryAdapter;
    private CollectionAdapter libraryCollectionsAdapter;
    private SongAdapter recentAdapter;
    private SongAdapter trendingAdapter;
    private SongAdapter allSongsAdapter;
    private SongAdapter searchResultsAdapter;
    private SongAdapter librarySongsAdapter;
    private final List<SongAdapter> songAdapters = new ArrayList<>();

    private final Runnable progressUpdater = new Runnable() {
        @Override
        public void run() {
            updateMiniProgress();
            handler.postDelayed(this, 500);
        }
    };

    private final PlayerManager.Listener playerListener = new PlayerManager.Listener() {
        @Override
        public void onSongChanged(Song song) {
            syncPlayback();
            updateMiniPlayer();
        }

        @Override
        public void onPlayStateChanged(boolean isPlaying) {
            syncPlayback();
            updateMiniPlayer();
        }
    };

    // =====================================================================
    //  LIFECYCLE
    // =====================================================================
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        com.example.spotifyclone.util.ThemeManager.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        playlistCoverPicker = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null) uploadPlaylistCover(uri);
        });
        audioPicker = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null) prepareAudioUpload(uri);
        });
        setContentView(R.layout.activity_main);

        player = PlayerManager.get(this);
        store = LibraryStore.get(this);
        musicApi = MusicApiService.getInstance();
        allSongs = SongRepository.getAll(this);

        bindViews();
        setSupportActionBar(toolbar);          // the toolbar hosts the Options Menu

        setupHome();
        setupSearch();
        setupLibrary();
        setupMiniPlayer();
        setupBottomNav();
        setupBackHandling();
        showTab(TAB_HOME);
        loadOnlineChart();
        if (SessionManager.get(this).isLoggedIn()) {
            SupabaseDatabaseService.get(this).syncLibrary(store, null);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        player.addListener(playerListener);
        store.addListener(this);
        refreshAll();
        handler.post(progressUpdater);
    }

    @Override
    protected void onPause() {
        super.onPause();
        player.removeListener(playerListener);
        store.removeListener(this);
        handler.removeCallbacks(progressUpdater);
    }

    /** Heart toggles anywhere in the app end up here, so every list stays in sync. */
    @Override
    public void onLibraryChanged() {
        refreshAll();
    }

    private void bindViews() {
        toolbar = findViewById(R.id.toolbar);
        homePanel = findViewById(R.id.home_panel);
        searchPanel = findViewById(R.id.search_panel);
        libraryPanel = findViewById(R.id.library_panel);
        bottomNav = findViewById(R.id.bottom_nav);

        tvGreeting = findViewById(R.id.tv_greeting);

        searchView = findViewById(R.id.search_view);
        searchHeader = findViewById(R.id.search_header);
        tvSearchTitle = findViewById(R.id.tv_search_title);
        tvBrowseTitle = findViewById(R.id.tv_browse_title);
        rvCategories = findViewById(R.id.rv_categories);
        rvSearchResults = findViewById(R.id.rv_search_results);
        tvSearchEmpty = findViewById(R.id.tv_search_empty);

        libraryChipsScroll = findViewById(R.id.library_chips_scroll);
        libraryChips = findViewById(R.id.library_chips);
        collectionHeader = findViewById(R.id.collection_header);
        tvCollectionTitle = findViewById(R.id.tv_collection_title);
        tvCollectionSubtitle = findViewById(R.id.tv_collection_subtitle);
        rvLibraryCollections = findViewById(R.id.rv_library_collections);
        rvLibrarySongs = findViewById(R.id.rv_library_songs);
        tvLibraryEmpty = findViewById(R.id.tv_library_empty);
        fabCreate = findViewById(R.id.fab_create_playlist);

        miniPlayer = findViewById(R.id.mini_player);
        miniArt = findViewById(R.id.mini_art);
        tvMiniTitle = findViewById(R.id.tv_mini_title);
        tvMiniArtist = findViewById(R.id.tv_mini_artist);
        btnMiniLike = findViewById(R.id.btn_mini_like);
        btnMiniPlay = findViewById(R.id.btn_mini_play);
        miniProgress = findViewById(R.id.mini_progress);
    }

    private SongAdapter newSongAdapter(SongAdapter.Style style) {
        SongAdapter adapter = new SongAdapter(style, store, this);
        songAdapters.add(adapter);
        return adapter;
    }

    // =====================================================================
    //  OPTIONS MENU (Toolbar) + SUBMENU
    // =====================================================================
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();

        // --- SubMenu: Sort Tracks ---
        if (id == R.id.sort_default) {
            return applySort(item, SORT_DEFAULT);
        } else if (id == R.id.sort_title) {
            return applySort(item, SORT_TITLE);
        } else if (id == R.id.sort_artist) {
            return applySort(item, SORT_ARTIST);
        } else if (id == R.id.sort_duration) {
            return applySort(item, SORT_DURATION);
        }

        if (id == R.id.action_new_playlist) {
            showCreatePlaylistDialog(null);
            return true;
        } else if (id == R.id.action_shuffle_all) {
            shuffleAll();
            return true;
        } else if (id == R.id.action_account) {
            startActivity(new Intent(this, AuthActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private boolean applySort(MenuItem item, int mode) {
        sortMode = mode;
        item.setChecked(true);
        refreshAll();
        return true;
    }

    private void shuffleAll() {
        Song pick = allSongs.get(random.nextInt(allSongs.size()));
        player.setShuffle(true);
        player.playSong(allSongs, pick);
        Toast.makeText(this, R.string.shuffle_on, Toast.LENGTH_SHORT).show();
    }

    // =====================================================================
    //  CONTEXT MENU (long click on any song) - items are handled here
    // =====================================================================
    @Override
    public void onSongLongClick(Song song) {
        contextSong = song;       // remember which song the menu belongs to
    }

    @Override
    public boolean onContextItemSelected(@NonNull MenuItem item) {
        Song song = contextSong;
        if (song == null) {
            return super.onContextItemSelected(item);
        }
        int id = item.getItemId();

        if (id == R.id.ctx_play_next) {
            player.playNext(song);
            Toast.makeText(this, R.string.toast_play_next, Toast.LENGTH_SHORT).show();
            return true;
        } else if (id == R.id.ctx_add_queue) {
            player.addToQueue(song);
            Toast.makeText(this, R.string.toast_added_queue, Toast.LENGTH_SHORT).show();
            return true;
        } else if (id == R.id.ctx_add_playlist) {
            showAddToPlaylistDialog(song);
            return true;
        } else if (id == R.id.ctx_like) {
            boolean nowLiked = store.toggleLike(song.getId());
            Toast.makeText(this, nowLiked ? R.string.toast_liked : R.string.toast_unliked,
                    Toast.LENGTH_SHORT).show();
            return true;
        } else if (id == R.id.ctx_details) {
            openDetail(song);
            return true;
        } else if (id == R.id.ctx_share) {
            ShareHelper.shareSong(this, song);        // IMPLICIT INTENT
            return true;
        }
        return super.onContextItemSelected(item);
    }

    // =====================================================================
    //  BOTTOM NAVIGATION + BACK BUTTON
    // =====================================================================
    private void setupBottomNav() {
        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_home) {
                showTab(TAB_HOME);
            } else if (id == R.id.nav_search) {
                showTab(TAB_SEARCH);
            } else if (id == R.id.nav_library) {
                showTab(TAB_LIBRARY);
            }
            return true;
        });
    }

    private void showTab(int tab) {
        currentTab = tab;
        homePanel.setVisibility(tab == TAB_HOME ? View.VISIBLE : View.GONE);
        searchPanel.setVisibility(tab == TAB_SEARCH ? View.VISIBLE : View.GONE);
        libraryPanel.setVisibility(tab == TAB_LIBRARY ? View.VISIBLE : View.GONE);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(tab == TAB_SEARCH ? R.string.nav_search
                    : tab == TAB_LIBRARY ? R.string.nav_library : R.string.app_name);
        }
        refreshAll();
    }

    private void setupBackHandling() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (currentTab == TAB_LIBRARY && openKey != null) {
                    closeCollection();
                } else if (currentTab == TAB_SEARCH
                        && (searchCategory != null || !searchQuery.trim().isEmpty())) {
                    clearSearch();
                } else if (currentTab != TAB_HOME) {
                    bottomNav.setSelectedItemId(R.id.nav_home);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    // =====================================================================
    //  HOME
    // =====================================================================
    private void setupHome() {
        quickAdapter = new CollectionAdapter(CollectionAdapter.Style.TILE, this);
        RecyclerView rvQuick = findViewById(R.id.rv_quick);
        rvQuick.setLayoutManager(new GridLayoutManager(this, 2));
        rvQuick.setAdapter(quickAdapter);

        recentAdapter = newSongAdapter(SongAdapter.Style.CARD);
        setupHorizontal((RecyclerView) findViewById(R.id.rv_recent), recentAdapter);

        madeForYouAdapter = new CollectionAdapter(CollectionAdapter.Style.CARD, this);
        setupHorizontal((RecyclerView) findViewById(R.id.rv_made_for_you), madeForYouAdapter);

        trendingAdapter = newSongAdapter(SongAdapter.Style.CARD);
        setupHorizontal((RecyclerView) findViewById(R.id.rv_trending), trendingAdapter);

        allSongsAdapter = newSongAdapter(SongAdapter.Style.ROW);
        RecyclerView rvAll = findViewById(R.id.rv_all_songs);
        rvAll.setLayoutManager(new LinearLayoutManager(this));
        rvAll.setAdapter(allSongsAdapter);
    }

    private void setupHorizontal(RecyclerView rv, RecyclerView.Adapter<?> adapter) {
        rv.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rv.setAdapter(adapter);
    }

    private void refreshHome() {
        tvGreeting.setText(greeting());

        List<Song> recent = SongRepository.getByIds(this, store.getRecentIds());
        if (recent.isEmpty()) {
            List<Song> fallback = onlineChart.isEmpty() ? allSongs : onlineChart;
            recent = new ArrayList<>(fallback.subList(0, Math.min(6, fallback.size())));
        }
        recentAdapter.submit(recent);

        List<MusicCollection> mixes = CollectionRepository.mixes(this);
        madeForYouAdapter.submit(onlineMadeForYou == null
                ? mixes : Collections.singletonList(onlineMadeForYou));

        List<MusicCollection> quick = new ArrayList<>();
        quick.add(CollectionRepository.liked(this));
        quick.addAll(CollectionRepository.playlists(this));
        quick.addAll(mixes);
        quickAdapter.submit(new ArrayList<>(quick.subList(0, Math.min(6, quick.size()))));

        List<Song> trending = onlineChart.isEmpty() ? new ArrayList<>(allSongs) : new ArrayList<>(onlineChart);
        if (onlineChart.isEmpty()) {
            Collections.sort(trending, (a, b) -> Integer.compare(b.getPopularity(), a.getPopularity()));
        }
        trendingAdapter.submit(new ArrayList<>(trending.subList(0, Math.min(6, trending.size()))));

        allSongsAdapter.submit(sorted(allSongs));
    }

    private void loadOnlineChart() {
        musicApi.fetchChart(new MusicApiService.Callback() {
            @Override
            public void onSuccess(List<Song> songs) {
                if (isFinishing() || isDestroyed() || songs == null || songs.isEmpty()) return;
                SongRepository.cacheRemoteSongs(MainActivity.this, songs);
                onlineChart = new ArrayList<>(songs);
                onlineMadeForYou = new MusicCollection(MusicCollection.KIND_REMOTE, "deezer-chart",
                        getString(R.string.section_made_for_you), getString(R.string.online_deezer_chart),
                        SongRepository.PALETTE[2][0], SongRepository.PALETTE[2][1], onlineChart);
                refreshHome();
            }

            @Override
            public void onError(Exception error) {
                // Home remains populated from the bundled offline catalogue.
            }
        });
    }

    private String greeting() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour < 12) {
            return getString(R.string.greeting_morning);
        } else if (hour < 18) {
            return getString(R.string.greeting_afternoon);
        }
        return getString(R.string.greeting_evening);
    }

    // =====================================================================
    //  SEARCH & BROWSE
    // =====================================================================
    private void setupSearch() {
        categoryAdapter = new CollectionAdapter(CollectionAdapter.Style.CATEGORY, this);
        rvCategories.setLayoutManager(new GridLayoutManager(this, 2));
        rvCategories.setAdapter(categoryAdapter);

        searchResultsAdapter = newSongAdapter(SongAdapter.Style.ROW);
        rvSearchResults.setLayoutManager(new LinearLayoutManager(this));
        rvSearchResults.setAdapter(searchResultsAdapter);

        searchView.setIconifiedByDefault(false);
        searchView.setQueryHint(getString(R.string.search_hint));
        searchView.clearFocus();
        searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                searchQuery = query;
                refreshSearch();
                searchView.clearFocus();
                return true;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                searchQuery = newText;      // filtered on every keystroke (real time)
                refreshSearch();
                return true;
            }
        });

        findViewById(R.id.btn_search_clear).setOnClickListener(v -> clearSearch());
    }

    private void clearSearch() {
        searchQuery = "";
        searchCategory = null;
        searchView.setQuery("", false);
        searchView.clearFocus();
        refreshSearch();
    }

    private void refreshSearch() {
        categoryAdapter.submit(CollectionRepository.categories(this));

        String query = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        boolean resultsMode = !query.isEmpty() || searchCategory != null;

        tvBrowseTitle.setVisibility(resultsMode ? View.GONE : View.VISIBLE);
        rvCategories.setVisibility(resultsMode ? View.GONE : View.VISIBLE);
        searchHeader.setVisibility(resultsMode ? View.VISIBLE : View.GONE);
        rvSearchResults.setVisibility(resultsMode ? View.VISIBLE : View.GONE);

        if (!resultsMode) {
            cancelRemoteSearch();
            completedRemoteSearchKey = null;
            tvSearchEmpty.setVisibility(View.GONE);
            return;
        }

        List<Song> results = new ArrayList<>();
        for (Song s : allSongs) {
            if (searchCategory != null && !searchCategory.equals(s.getGenre())) {
                continue;
            }
            if (!query.isEmpty()
                    && !s.getTitle().toLowerCase(Locale.ROOT).contains(query)
                    && !s.getArtist().toLowerCase(Locale.ROOT).contains(query)
                    && !s.getAlbum().toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            results.add(s);
        }
        List<Song> localFallback = sorted(results);
        tvSearchTitle.setText(searchCategory != null ? searchCategory : getString(R.string.search_results));
        String requestKey = query.isEmpty() ? "genre:" + searchCategory : "query:" + query;
        boolean alreadyLoaded = requestKey.equals(completedRemoteSearchKey);
        if (!alreadyLoaded) {
            searchResultsAdapter.submit(localFallback);
            tvSearchEmpty.setText(localFallback.isEmpty() ? R.string.search_loading : R.string.empty_search);
            tvSearchEmpty.setVisibility(localFallback.isEmpty() ? View.VISIBLE : View.GONE);
            rvSearchResults.setVisibility(localFallback.isEmpty() ? View.GONE : View.VISIBLE);
        }
        requestRemoteSearch(requestKey, query, searchCategory, localFallback);
    }

    private void requestRemoteSearch(String key, String query, String genre, List<Song> localFallback) {
        if (key.equals(activeRemoteSearchKey) || key.equals(completedRemoteSearchKey)) return;
        cancelRemoteSearch();
        int generation = ++remoteSearchGeneration;
        activeRemoteSearchKey = key;
        remoteSearchRunnable = () -> {
            remoteSearchRunnable = null;
            MusicApiService.Callback callback = new MusicApiService.Callback() {
                @Override
                public void onSuccess(List<Song> songs) {
                    if (generation != remoteSearchGeneration || isFinishing() || isDestroyed()) return;
                    activeRemoteSearchKey = null;
                    completedRemoteSearchKey = key;
                    List<Song> results = songs.isEmpty() ? localFallback : songs;
                    SongRepository.cacheRemoteSongs(MainActivity.this, results);
                    searchResultsAdapter.submit(results);
                    tvSearchEmpty.setText(R.string.empty_search);
                    tvSearchEmpty.setVisibility(results.isEmpty() ? View.VISIBLE : View.GONE);
                    rvSearchResults.setVisibility(results.isEmpty() ? View.GONE : View.VISIBLE);
                }

                @Override
                public void onError(Exception error) {
                    if (generation != remoteSearchGeneration || isFinishing() || isDestroyed()) return;
                    activeRemoteSearchKey = null;
                    completedRemoteSearchKey = key;
                    searchResultsAdapter.submit(localFallback);
                    tvSearchEmpty.setText(R.string.empty_search);
                    tvSearchEmpty.setVisibility(localFallback.isEmpty() ? View.VISIBLE : View.GONE);
                    rvSearchResults.setVisibility(localFallback.isEmpty() ? View.GONE : View.VISIBLE);
                }
            };
            if (genre != null && !genre.isEmpty() && query.isEmpty()) {
                musicApi.searchDeezer(genre, callback);
            } else {
                musicApi.search(query, callback);
            }
        };
        handler.postDelayed(remoteSearchRunnable, query.isEmpty() ? 0 : 400);
    }

    private void cancelRemoteSearch() {
        remoteSearchGeneration++;
        activeRemoteSearchKey = null;
        if (remoteSearchRunnable != null) {
            handler.removeCallbacks(remoteSearchRunnable);
            remoteSearchRunnable = null;
        }
    }

    // =====================================================================
    //  YOUR LIBRARY
    // =====================================================================
    private void setupLibrary() {
        btnCollectionCover = findViewById(R.id.btn_collection_cover);
        imgCollectionCover = findViewById(R.id.img_collection_cover);
        btnUploadTrack = findViewById(R.id.btn_upload_track);
        btnCollectionCover.setOnClickListener(v -> {
            if (!SessionManager.get(this).isLoggedIn()) {
                promptSignInForUpload();
            } else {
                playlistCoverPicker.launch("image/*");
            }
        });
        btnUploadTrack.setOnClickListener(v -> {
            if (!SessionManager.get(this).isLoggedIn()) promptSignInForUpload();
            else audioPicker.launch("audio/*");
        });

        libraryCollectionsAdapter = new CollectionAdapter(CollectionAdapter.Style.ROW, this);
        rvLibraryCollections.setLayoutManager(new LinearLayoutManager(this));
        rvLibraryCollections.setAdapter(libraryCollectionsAdapter);

        librarySongsAdapter = newSongAdapter(SongAdapter.Style.ROW);
        rvLibrarySongs.setLayoutManager(new LinearLayoutManager(this));
        rvLibrarySongs.setAdapter(librarySongsAdapter);

        buildLibraryChips();

        findViewById(R.id.btn_collection_back).setOnClickListener(v -> closeCollection());
        findViewById(R.id.btn_collection_play).setOnClickListener(v -> playOpenCollection(false));
        findViewById(R.id.btn_collection_shuffle).setOnClickListener(v -> playOpenCollection(true));
        fabCreate.setOnClickListener(v -> showCreatePlaylistDialog(null));
        AnimUtils.applyPressScale(fabCreate);
    }

    // =====================================================================
    //  JAVA-BUILT UI (graded): the Library filter chips (Playlists / Songs / Artists)
    //  are created entirely in Java. res/layout/panel_library.xml only contains an
    //  EMPTY LinearLayout (id library_chips) that receives them.
    // =====================================================================
    private void buildLibraryChips() {
        libraryChips.removeAllViews();
        addLibraryChip(getString(R.string.chip_playlists), FILTER_PLAYLISTS);
        addLibraryChip(getString(R.string.chip_songs), FILTER_SONGS);
        addLibraryChip(getString(R.string.chip_artists), FILTER_ARTISTS);
        styleLibraryChips();
    }

    private void addLibraryChip(String label, final int filter) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(14);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setPadding(dp(16), dp(8), dp(16), dp(8));
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setTag(filter);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(8));
        chip.setLayoutParams(lp);

        chip.setOnClickListener(v -> {
            libraryFilter = filter;
            styleLibraryChips();
            refreshLibrary();
        });
        AnimUtils.applyPressScale(chip);
        libraryChips.addView(chip);
    }

    private void styleLibraryChips() {
        for (int i = 0; i < libraryChips.getChildCount(); i++) {
            TextView chip = (TextView) libraryChips.getChildAt(i);
            Object tag = chip.getTag();
            boolean selected = tag instanceof Integer && ((Integer) tag) == libraryFilter;
            chip.setBackgroundResource(selected ? R.drawable.bg_chip_selected : R.drawable.bg_chip);
            chip.setTextColor(ContextCompat.getColor(this,
                    selected ? R.color.black : R.color.text_primary));
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private MusicCollection resolveOpenCollection() {
        if (openKey == null) {
            return null;
        }
        if (openKind == MusicCollection.KIND_REMOTE) {
            if (openOnlineCollection == null || !openOnlineCollection.getKey().equals(openKey)) {
                openKey = null;
                return null;
            }
            return openOnlineCollection;
        }
        MusicCollection c = CollectionRepository.find(this, openKind, openKey);
        if (c == null) {
            openKey = null;       // e.g. the playlist was deleted
        }
        return c;
    }

    private void refreshLibrary() {
        MusicCollection open = resolveOpenCollection();
        boolean inCollection = open != null;

        collectionHeader.setVisibility(inCollection ? View.VISIBLE : View.GONE);
        libraryChipsScroll.setVisibility(inCollection ? View.GONE : View.VISIBLE);
        if (btnUploadTrack != null) btnUploadTrack.setVisibility(inCollection ? View.GONE : View.VISIBLE);
        if (btnCollectionCover != null) {
            btnCollectionCover.setVisibility(inCollection && openKind == MusicCollection.KIND_PLAYLIST
                    ? View.VISIBLE : View.GONE);
        }

        List<Song> songsToShow = null;
        List<MusicCollection> collectionsToShow = null;

        if (inCollection) {
            tvCollectionTitle.setText(open.getTitle());
            tvCollectionSubtitle.setText(open.getSubtitle());
            ArtworkLoader.loadUrl(imgCollectionCover, open.getCoverUrl(), R.drawable.ic_music_note);
            songsToShow = sorted(open.getSongs());
        } else if (libraryFilter == FILTER_SONGS) {
            songsToShow = sorted(allSongs);
        } else if (libraryFilter == FILTER_ARTISTS) {
            collectionsToShow = CollectionRepository.artists(this);
        } else {
            collectionsToShow = new ArrayList<>();
            collectionsToShow.add(CollectionRepository.liked(this));
            collectionsToShow.addAll(CollectionRepository.playlists(this));
        }

        if (songsToShow != null) {
            librarySongsAdapter.submit(songsToShow);
            rvLibrarySongs.setVisibility(songsToShow.isEmpty() ? View.GONE : View.VISIBLE);
            rvLibraryCollections.setVisibility(View.GONE);
            tvLibraryEmpty.setVisibility(songsToShow.isEmpty() ? View.VISIBLE : View.GONE);
        } else {
            libraryCollectionsAdapter.submit(collectionsToShow);
            rvLibraryCollections.setVisibility(View.VISIBLE);
            rvLibrarySongs.setVisibility(View.GONE);
            tvLibraryEmpty.setVisibility(View.GONE);
        }

        if (inCollection || libraryFilter != FILTER_PLAYLISTS) {
            fabCreate.hide();
        } else {
            fabCreate.show();
        }
    }

    private void openCollection(MusicCollection c) {
        openKind = c.getKind();
        openKey = c.getKey();
        openOnlineCollection = c.getKind() == MusicCollection.KIND_REMOTE ? c : null;
        if (currentTab != TAB_LIBRARY) {
            bottomNav.setSelectedItemId(R.id.nav_library);     // triggers showTab()
        } else {
            refreshLibrary();
        }
    }

    private void closeCollection() {
        openKey = null;
        openOnlineCollection = null;
        refreshLibrary();
    }

    private void playOpenCollection(boolean shuffle) {
        MusicCollection c = resolveOpenCollection();
        if (c == null || c.getSongs().isEmpty()) {
            Toast.makeText(this, R.string.empty_collection, Toast.LENGTH_SHORT).show();
            return;
        }
        List<Song> songs = c.getSongs();
        Song start = shuffle ? songs.get(random.nextInt(songs.size())) : songs.get(0);
        player.setShuffle(shuffle);
        player.playSong(songs, start);
    }

    private void promptSignInForUpload() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.upload_sign_in_title)
                .setMessage(R.string.upload_sign_in_message)
                .setPositiveButton(R.string.auth_sign_in, (dialog, which) -> startActivity(new Intent(this, AuthActivity.class)))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void uploadPlaylistCover(Uri uri) {
        if (openKind != MusicCollection.KIND_PLAYLIST || openKey == null) return;
        final Playlist playlist;
        try {
            long localId = Long.parseLong(openKey);
            Playlist match = null;
            for (Playlist item : store.getPlaylists()) if (item.getId() == localId) { match = item; break; }
            playlist = match;
        } catch (RuntimeException e) { return; }
        if (playlist == null) return;

        ProgressDialog progress = ProgressDialog.show(this, null, getString(R.string.uploading_playlist_cover), true, false);
        CloudinaryService.get(this).uploadImage(uri, new CloudinaryService.Callback() {
            @Override public void onSuccess(String secureUrl) {
                dismissProgress(progress);
                store.setPlaylistCoverUrl(playlist.getId(), secureUrl);
                refreshLibrary();
                Toast.makeText(MainActivity.this, R.string.playlist_cover_updated, Toast.LENGTH_SHORT).show();
            }
            @Override public void onError(String message) {
                dismissProgress(progress);
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void prepareAudioUpload(Uri uri) {
        try {
            String mime = getContentResolver().getType(uri);
            if (mime != null && !mime.toLowerCase(Locale.ROOT).startsWith("audio/")) {
                Toast.makeText(this, R.string.choose_audio, Toast.LENGTH_SHORT).show();
                return;
            }
        } catch (RuntimeException e) {
            Toast.makeText(this, R.string.read_audio_failed, Toast.LENGTH_SHORT).show();
            return;
        }

        String fileName = displayName(uri);
        ProgressDialog metadataProgress = ProgressDialog.show(this, null,
                getString(R.string.reading_audio_metadata), true, false);
        new Thread(() -> {
            AudioInfo info = readAudioInfo(uri);
            if (info.durationMs <= 0) info.durationMs = probeAudioDuration(uri);
            handler.post(() -> {
                dismissProgress(metadataProgress);
                if (isFinishing() || isDestroyed()) return;
                showAudioUploadDialog(uri, fileName, info);
            });
        }, "BeatifyAudioMetadata").start();
    }

    private void showAudioUploadDialog(Uri uri, String fileName, AudioInfo info) {
        String[] filenameParts = parseArtistAndTitle(fileName);
        String fallbackTitle = info.title.isEmpty() ? filenameParts[1] : info.title;
        EditText titleInput = new EditText(this);
        titleInput.setSingleLine(true);
        titleInput.setHint(R.string.track_title_hint);
        titleInput.setText(fallbackTitle.isEmpty() ? getString(R.string.untitled_track) : fallbackTitle);
        EditText artistInput = new EditText(this);
        artistInput.setSingleLine(true);
        artistInput.setHint(R.string.track_artist_hint);
        String fallbackArtist = info.artist.isEmpty() ? filenameParts[0] : info.artist;
        artistInput.setText(fallbackArtist.isEmpty() ? getString(R.string.unknown_artist) : fallbackArtist);
        EditText lyricsInput = new EditText(this);
        lyricsInput.setHint(R.string.lyrics_optional);
        lyricsInput.setSingleLine(false);
        lyricsInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        lyricsInput.setMinLines(3);
        lyricsInput.setMaxLines(6);
        lyricsInput.setGravity(Gravity.TOP | Gravity.START);
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(24), dp(4), dp(24), 0);
        fields.addView(titleInput, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));
        fields.addView(artistInput, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));
        fields.addView(lyricsInput, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.upload_mp3)
                .setMessage(info.durationMs > 0
                        ? getString(R.string.duration_prefix, TimeUtils.format(info.durationMs))
                        : getString(R.string.duration_unknown))
                .setView(fields)
                .setPositiveButton(R.string.upload, (dialog, which) -> {
                    String title = titleInput.getText().toString().trim();
                    String artist = artistInput.getText().toString().trim();
                    if (title.isEmpty() || artist.isEmpty()) {
                        Toast.makeText(this, R.string.track_details_required, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String lyrics = lyricsInput.getText().toString().trim();
                    uploadAudioTrack(uri, fileName, title, artist, info.durationMs, lyrics);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void uploadAudioTrack(Uri uri, String fileName, String title, String artist,
                                  long durationMs, String lyrics) {
        ProgressDialog progress = ProgressDialog.show(this, null, getString(R.string.uploading_full_audio), true, false);
        CloudinaryService.get(this).uploadAudio(uri, new CloudinaryService.Callback() {
            @Override public void onSuccess(String secureUrl) {
                dismissProgress(progress);
                long id = Long.MIN_VALUE + (System.nanoTime() & Long.MAX_VALUE);
                int[] colors = SongRepository.PALETTE[(int) Math.floorMod(id, SongRepository.PALETTE.length)];
                Song uploaded = new Song(id, title, artist, getString(R.string.my_uploads), getString(R.string.upload_category), 0,
                        fileName, 0, durationMs, colors[0], colors[1], artist, "", lyrics, 0,
                        secureUrl, null, "cloudinary");
                SongRepository.cacheRemoteSongs(MainActivity.this, Collections.singletonList(uploaded));
                if (!lyrics.isEmpty()) store.cacheLyrics(id, lyrics);

                if (!store.isLiked(id)) store.toggleLike(id);
                Playlist uploads = null;
                for (Playlist playlist : store.getPlaylists()) {
                    if (getString(R.string.my_uploads).equalsIgnoreCase(playlist.getName()) || "My Uploads".equalsIgnoreCase(playlist.getName())) { uploads = playlist; break; }
                }
                if (uploads == null) uploads = store.createPlaylist(getString(R.string.my_uploads), Collections.emptyList());
                store.addToPlaylist(uploads.getId(), id);
                refreshAll();
                Toast.makeText(MainActivity.this, R.string.upload_added_to_library, Toast.LENGTH_LONG).show();
            }
            @Override public void onError(String message) {
                dismissProgress(progress);
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private AudioInfo readAudioInfo(Uri uri) {
        AudioInfo info = new AudioInfo();
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(this, uri);
            String title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
            String artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
            String duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            info.title = usableMetadata(title);
            info.artist = usableMetadata(artist);
            if (duration != null) {
                long parsedDuration = Long.parseLong(duration);
                info.durationMs = parsedDuration > 0 ? parsedDuration : 0L;
            }
        } catch (Exception e) {
            android.util.Log.d("BeatifyUpload", "Audio metadata unavailable; use file name and entered artist.", e);
        } finally {
            try { retriever.release(); } catch (Exception ignored) { }
        }
        return info;
    }

    private long probeAudioDuration(Uri uri) {
        MediaPlayer mediaPlayer = null;
        try {
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(this, uri);
            mediaPlayer.prepare();
            int durationMs = mediaPlayer.getDuration();
            return durationMs > 0 ? durationMs : 0L;
        } catch (Exception e) {
            android.util.Log.d("BeatifyUpload", "Could not probe audio duration.", e);
            return 0L;
        } finally {
            if (mediaPlayer != null) {
                try { mediaPlayer.release(); } catch (RuntimeException ignored) { }
            }
        }
    }

    private static String usableMetadata(String value) {
        if (value == null || value.trim().isEmpty()) return "";
        String original = value.trim();
        if (!isGarbledMetadata(original)) return original;

        String repaired = tryUtf8Redecode(original, StandardCharsets.ISO_8859_1);
        if (!repaired.isEmpty() && !isGarbledMetadata(repaired)) return repaired;
        try {
            repaired = tryUtf8Redecode(original, Charset.forName("GBK"));
            if (!repaired.isEmpty() && !isGarbledMetadata(repaired)) return repaired;
        } catch (RuntimeException ignored) { }
        return "";
    }

    private static String tryUtf8Redecode(String text, Charset sourceCharset) {
        try {
            if (!sourceCharset.newEncoder().canEncode(text)) return "";
            String candidate = new String(text.getBytes(sourceCharset), StandardCharsets.UTF_8).trim();
            return candidate.equals(text) ? "" : candidate;
        } catch (RuntimeException e) { return ""; }
    }

    private static boolean isGarbledMetadata(String text) {
        if (text == null || text.isEmpty()) return false;
        boolean hasCjk = false;
        boolean hasAscii = false;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            if (codePoint == 0xFFFD) return true;
            if (text.contains("áº") || text.contains("á»") || text.contains("ï¿½")
                    || text.contains("Ã") || text.contains("Â")) return true;
            if ((codePoint >= 0x3400 && codePoint <= 0x4DBF)
                    || (codePoint >= 0x4E00 && codePoint <= 0x9FFF)
                    || (codePoint >= 0xF900 && codePoint <= 0xFAFF)) hasCjk = true;
            if ((codePoint >= 'A' && codePoint <= 'Z') || (codePoint >= 'a' && codePoint <= 'z')) hasAscii = true;
            i += Character.charCount(codePoint);
        }
        return hasCjk && hasAscii;
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (column >= 0) {
                    String name = cursor.getString(column);
                    if (name != null && !name.trim().isEmpty()) return name;
                }
            }
        } catch (Exception e) {
            android.util.Log.d("BeatifyUpload", "Display name unavailable.", e);
        }
        return uri.getLastPathSegment() == null ? "track.mp3" : uri.getLastPathSegment();
    }

    private static String stripExtension(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        return (dot > 0 ? name.substring(0, dot) : name).trim();
    }

    private static String[] parseArtistAndTitle(String fileName) {
        String base = stripExtension(fileName);
        int separator = base.indexOf(" - ");
        if (separator <= 0 || separator + 3 >= base.length()) return new String[]{"", base};
        String artist = base.substring(0, separator).trim();
        String title = base.substring(separator + 3).trim();
        return artist.isEmpty() || title.isEmpty() ? new String[]{"", base} : new String[]{artist, title};
    }

    private static void dismissProgress(ProgressDialog progress) {
        try { if (progress != null && progress.isShowing()) progress.dismiss(); }
        catch (RuntimeException ignored) { }
    }

    private static final class AudioInfo {
        String title = "";
        String artist = "";
        long durationMs;
    }

    // ---------------------------------------------------------- collection / song clicks

    @Override
    public void onSongClick(Song song, List<Song> queue) {
        player.playSong(queue, song);
    }

    @Override
    public void onCollectionClick(MusicCollection collection) {
        if (collection.getKind() == MusicCollection.KIND_CATEGORY) {
            searchCategory = collection.getKey();        // Browse card -> filter songs
            refreshSearch();
        } else {
            openCollection(collection);
        }
    }

    @Override
    public void onCollectionLongClick(final MusicCollection collection) {
        if (collection.getKind() != MusicCollection.KIND_PLAYLIST) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(collection.getTitle())
                .setMessage(R.string.delete_playlist_message)
                .setPositiveButton(R.string.delete, (d, w) ->
                        store.deletePlaylist(Long.parseLong(collection.getKey())))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // =====================================================================
    //  PLAYLIST DIALOGS (AlertDialog)
    // =====================================================================
    /** Step 1: name the playlist. Step 2: pick the songs to add. */
    private void showCreatePlaylistDialog(final Song preselect) {
        final EditText input = new EditText(this);
        input.setHint(R.string.playlist_name_hint);
        input.setSingleLine(true);
        input.setText(getString(R.string.playlist_default_name, store.getPlaylists().size() + 1));
        input.selectAll();

        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(input, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.create_playlist)
                .setView(box)
                .setPositiveButton(R.string.next, (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) {
                        name = getString(R.string.playlist_default_name, store.getPlaylists().size() + 1);
                    }
                    showPickSongsDialog(name, preselect);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showPickSongsDialog(final String name, Song preselect) {
        final List<Song> pickableSongs = new ArrayList<>(allSongs);
        if (preselect != null) {
            boolean alreadyIncluded = false;
            for (Song local : pickableSongs) {
                if (local.getId() == preselect.getId()) {
                    alreadyIncluded = true;
                    break;
                }
            }
            if (!alreadyIncluded) pickableSongs.add(0, preselect);
        }
        final String[] titles = new String[pickableSongs.size()];
        final boolean[] checked = new boolean[pickableSongs.size()];
        for (int i = 0; i < pickableSongs.size(); i++) {
            Song s = pickableSongs.get(i);
            titles[i] = s.getTitle() + " · " + s.getArtist();
            checked[i] = preselect != null && s.getId() == preselect.getId();
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.add_songs)
                .setMultiChoiceItems(titles, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.create, (d, w) -> {
                    List<Long> ids = new ArrayList<>();
                    for (int i = 0; i < checked.length; i++) {
                        if (checked[i]) {
                            ids.add(pickableSongs.get(i).getId());
                        }
                    }
                    store.createPlaylist(name, ids);
                    Toast.makeText(this, getString(R.string.toast_playlist_created, name),
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showAddToPlaylistDialog(final Song song) {
        final List<Playlist> playlists = store.getPlaylists();
        String[] labels = new String[playlists.size() + 1];
        labels[0] = getString(R.string.new_playlist_item);
        for (int i = 0; i < playlists.size(); i++) {
            labels[i + 1] = playlists.get(i).getName();
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.ctx_add_playlist)
                .setItems(labels, (d, which) -> {
                    if (which == 0) {
                        showCreatePlaylistDialog(song);
                    } else {
                        boolean added = store.addToPlaylist(playlists.get(which - 1).getId(), song.getId());
                        Toast.makeText(this, added ? R.string.toast_added_playlist
                                : R.string.toast_already_in_playlist, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // =====================================================================
    //  SORTING + REFRESH
    // =====================================================================
    private List<Song> sorted(List<Song> input) {
        List<Song> out = new ArrayList<>(input);
        switch (sortMode) {
            case SORT_TITLE:
                Collections.sort(out, (a, b) -> a.getTitle().compareToIgnoreCase(b.getTitle()));
                break;
            case SORT_ARTIST:
                Collections.sort(out, (a, b) -> {
                    int c = a.getArtist().compareToIgnoreCase(b.getArtist());
                    return c != 0 ? c : a.getTitle().compareToIgnoreCase(b.getTitle());
                });
                break;
            case SORT_DURATION:
                Collections.sort(out, (a, b) -> Long.compare(a.getDurationMs(), b.getDurationMs()));
                break;
            default:
                break;
        }
        return out;
    }

    private void refreshAll() {
        refreshHome();
        refreshSearch();
        refreshLibrary();
        syncPlayback();
        updateMiniPlayer();
    }

    private void syncPlayback() {
        Song current = player.getCurrentSong();
        long id = current != null ? current.getId() : -1;
        for (SongAdapter adapter : songAdapters) {
            adapter.setPlayback(id, player.isPlaying());
        }
    }

    // =====================================================================
    //  MINI-PLAYER (docked above the bottom navigation)
    // =====================================================================
    private void setupMiniPlayer() {
        // Tap the mini-player -> full-screen player slides up (EXPLICIT INTENT)
        miniPlayer.setOnClickListener(v -> {
            Song current = player.getCurrentSong();
            if (current != null) {
                openPlayer(current);
            }
        });
        btnMiniPlay.setOnClickListener(v -> player.togglePlayPause());
        btnMiniLike.setOnClickListener(v -> {
            Song current = player.getCurrentSong();
            if (current != null) {
                store.toggleLike(current.getId());
                AnimUtils.heartBounce(btnMiniLike);
            }
        });
        AnimUtils.applyPressScale(btnMiniPlay);
        AnimUtils.applyPressScale(btnMiniLike);
    }

    private void updateMiniPlayer() {
        Song song = player.getCurrentSong();
        if (song == null) {
            miniPlayer.setVisibility(View.GONE);
            return;
        }
        miniPlayer.setVisibility(View.VISIBLE);
        tvMiniTitle.setText(song.getTitle());
        boolean isItunes = "itunes".equals(song.getSource());
        boolean isDeezer = "deezer".equals(song.getSource());
        tvMiniArtist.setText(isItunes
                ? song.getArtist() + " " + getString(R.string.itunes_short_credit)
                : isDeezer ? song.getArtist() + " " + getString(R.string.deezer_short_credit) : song.getArtist());
        if (isItunes && song.getStoreUrl() != null) {
            tvMiniArtist.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW,
                    android.net.Uri.parse(song.getStoreUrl()))));
        } else {
            tvMiniArtist.setOnClickListener(null);
        }
        CoverUtils.applyCover(miniArt, song, 6);
        ArtworkLoader.load(miniArt, song, R.drawable.ic_music_note);
        btnMiniPlay.setImageResource(player.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);

        boolean liked = store.isLiked(song.getId());
        btnMiniLike.setImageResource(liked ? R.drawable.ic_favorite : R.drawable.ic_favorite_border);
        ImageViewCompat.setImageTintList(btnMiniLike, android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(this, liked ? R.color.spotify_green : R.color.text_primary)));
    }

    private void updateMiniProgress() {
        int duration = player.getDuration();
        if (player.getCurrentSong() == null || duration <= 0) {
            miniProgress.setProgressCompat(0, false);
            return;
        }
        int percent = (int) (100L * player.getCurrentPosition() / duration);
        miniProgress.setProgressCompat(percent, true);
    }

    // =====================================================================
    //  EXPLICIT INTENTS (+ activity transition animations)
    // =====================================================================
    private void openPlayer(Song song) {
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra(Song.EXTRA_SONG, song);                  // Parcelable extra
        startActivity(intent);
        overridePendingTransition(R.anim.slide_up, 0);           // slides up like Spotify
    }

    private void openDetail(Song song) {
        Intent intent = new Intent(this, SongDetailActivity.class);
        intent.putExtra(Song.EXTRA_SONG, song);
        startActivity(intent);
        overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
    }
}
