package com.gathin.tvhome;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.List;

final class SpotifyMiniPlayer {
    private static final String PKG_SPOTIFY_TV = "com.spotify.tv.android";
    private static final String PKG_SPOTIFY_MOBILE = "com.spotify.music";
    private static final String PKG_YANDEX_MUSIC = "ru.yandex.music";
    private static final String PKG_KINOPOISK_TV = "ru.kinopoisk.tv";
    private static final String PKG_KINOPOISK = "ru.kinopoisk";

    private final Context context;
    private final View root;
    private final View grid;
    private final View container;
    private final View trackArea;
    private final ImageView artView;
    private final TextView titleView;
    private final TextView artistView;
    private final ImageButton btnPrev;
    private final ImageButton btnPlayPause;
    private final ImageButton btnNext;
    private final float density;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private MediaSessionManager sessionManager;
    private ComponentName listenerComponent;
    private MediaController activeController;
    private String activePkg;
    private boolean shown;
    private long keepPausedUntilMs;
    private float targetTopY = Float.NaN;
    private int lockedRootHeight = -1;
    private float scrollFadeProgress = 0f;
    private float scrollShiftY = 0f;
    private final Runnable hidePausedRunnable = this::renderController;
    private Bitmap lastRawArt;
    private Bitmap lastRoundedArt;

    private final MediaController.Callback controllerCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            renderController();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            renderController();
        }

        @Override
        public void onSessionDestroyed() {
            detachController();
            refreshSessions();
        }
    };

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsListener = controllers -> {
        bindBestSpotifyController(controllers);
    };

    SpotifyMiniPlayer(Context context, View root) {
        this.context = context;
        this.root = root;
        this.grid = root.findViewById(R.id.grid);
        this.density = context.getResources().getDisplayMetrics().density;
        this.container = root.findViewById(R.id.spotifyMiniPlayer);
        this.trackArea = root.findViewById(R.id.playerTrackArea);
        this.artView = root.findViewById(R.id.playerArt);
        this.titleView = root.findViewById(R.id.playerTitle);
        this.artistView = root.findViewById(R.id.playerArtist);
        this.btnPrev = root.findViewById(R.id.btnPlayerPrev);
        this.btnPlayPause = root.findViewById(R.id.btnPlayerPlayPause);
        this.btnNext = root.findViewById(R.id.btnPlayerNext);

        if (container != null) {
            trackArea.setOnClickListener(v -> openSpotifyApp());
            btnPrev.setOnClickListener(v -> sendMediaAction(android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS, 0));
            btnPlayPause.setOnClickListener(v -> sendMediaAction(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 1));
            btnNext.setOnClickListener(v -> sendMediaAction(android.view.KeyEvent.KEYCODE_MEDIA_NEXT, 2));

            if (grid != null) {
                grid.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> syncPositionFromGrid());
            }
            container.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (b - t > 0) syncPositionFromGrid();
            });
        }
    }

    boolean isVisible() {
        return container != null && container.getVisibility() == View.VISIBLE && shown && scrollFadeProgress < 0.85f;
    }

    void setScrollFade(float progress, float shiftY) {
        this.scrollFadeProgress = Math.min(1f, Math.max(0f, progress));
        this.scrollShiftY = shiftY;
        if (container == null || !shown) return;
        container.animate().cancel();
        float alpha = 1f - this.scrollFadeProgress;
        if (alpha <= 0.01f) {
            container.setAlpha(0f);
            if (container.getVisibility() == View.VISIBLE) {
                container.setVisibility(View.INVISIBLE);
            }
        } else {
            if (container.getVisibility() != View.VISIBLE) {
                container.setVisibility(View.VISIBLE);
            }
            container.setAlpha(alpha);
            if (!Float.isNaN(targetTopY) && targetTopY > 0f) {
                container.setY(targetTopY + this.scrollShiftY);
            }
        }
    }

    View firstFocusableView() {
        return btnPlayPause;
    }

    private void sendMediaAction(int keyCode, int actionType) {
        if (activeController == null) refreshSessions();
        if (activeController != null) {
            try {
                if (actionType == 0) {
                    activeController.getTransportControls().skipToPrevious();
                } else if (actionType == 2) {
                    activeController.getTransportControls().skipToNext();
                } else {
                    PlaybackState st = activeController.getPlaybackState();
                    boolean playing = st != null && st.getState() == PlaybackState.STATE_PLAYING;
                    if (playing) {
                        keepPausedUntilMs = android.os.SystemClock.uptimeMillis() + 5000L;
                        handler.removeCallbacks(hidePausedRunnable);
                        handler.postDelayed(hidePausedRunnable, 5050L);
                        activeController.getTransportControls().pause();
                    } else {
                        keepPausedUntilMs = 0L;
                        handler.removeCallbacks(hidePausedRunnable);
                        activeController.getTransportControls().play();
                    }
                }
            } catch (RuntimeException ignored) {
            }
        } else {
            android.media.AudioManager am = (android.media.AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                long now = android.os.SystemClock.uptimeMillis();
                am.dispatchMediaKeyEvent(new android.view.KeyEvent(now, now, android.view.KeyEvent.ACTION_DOWN, keyCode, 0));
                am.dispatchMediaKeyEvent(new android.view.KeyEvent(now, now, android.view.KeyEvent.ACTION_UP, keyCode, 0));
            }
        }
        handler.postDelayed(this::renderController, 180L);
    }

    void updateDockAnchorY(float dockTopInRoot) {
        if (container == null || Float.isNaN(dockTopInRoot) || dockTopInRoot <= 0f) return;
        int curRootH = root != null ? root.getHeight() : 0;
        if (!Float.isNaN(targetTopY) && targetTopY > 90f * density && curRootH > 0 && curRootH == lockedRootHeight) {
            container.setY(targetTopY + scrollShiftY);
            return;
        }
        float playerH = container.getHeight() > 0 ? container.getHeight() : (62f * density);
        float y = dockTopInRoot - 24f * density - playerH;
        if (y > 90f * density) {
            targetTopY = y;
            if (curRootH > 0) lockedRootHeight = curRootH;
            container.setTranslationY(0f);
            container.setY(y + scrollShiftY);
        }
    }

    void syncPositionFromGrid() {
        if (container == null || grid == null) return;
        int padTop = grid.getPaddingTop();
        if (padTop > 0) {
            int[] gLoc = new int[2];
            int[] rLoc = new int[2];
            grid.getLocationInWindow(gLoc);
            root.getLocationInWindow(rLoc);
            float dockTopInRoot = (gLoc[1] - rLoc[1]) + padTop + 6f * density;
            updateDockAnchorY(dockTopInRoot);
        } else if (!Float.isNaN(targetTopY) && targetTopY > 90f * density) {
            container.setY(targetTopY + scrollShiftY);
        }
    }

    void start() {
        if (container == null) return;
        try {
            if (sessionManager == null) {
                sessionManager = (MediaSessionManager) context.getSystemService(Context.MEDIA_SESSION_SERVICE);
                listenerComponent = new ComponentName(context, GuardRevival.class);
            }
            if (sessionManager != null) {
                sessionManager.removeOnActiveSessionsChangedListener(sessionsListener);
                sessionManager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent, handler);
                refreshSessions();
            }
        } catch (SecurityException ignored) {
            hideImmediate();
        }
    }

    void stop() {
        keepPausedUntilMs = 0L;
        handler.removeCallbacks(hidePausedRunnable);
        if (sessionManager != null) {
            try {
                sessionManager.removeOnActiveSessionsChangedListener(sessionsListener);
            } catch (RuntimeException ignored) {
            }
        }
        detachController();
    }

    void refreshSessions() {
        if (sessionManager == null || listenerComponent == null) return;
        try {
            List<MediaController> list = sessionManager.getActiveSessions(listenerComponent);
            bindBestSpotifyController(list);
        } catch (SecurityException ignored) {
            hideImmediate();
        }
    }

    private void bindBestSpotifyController(List<MediaController> controllers) {
        MediaController found = null;
        if (controllers != null) {
            for (MediaController c : controllers) {
                if (c == null) continue;
                String pkg = c.getPackageName();
                if (PKG_SPOTIFY_TV.equals(pkg) || PKG_SPOTIFY_MOBILE.equals(pkg)
                        || PKG_YANDEX_MUSIC.equals(pkg) || PKG_KINOPOISK_TV.equals(pkg) || PKG_KINOPOISK.equals(pkg)) {
                    found = c;
                    if (c.getPlaybackState() != null && c.getPlaybackState().getState() == PlaybackState.STATE_PLAYING) {
                        break;
                    }
                }
            }
        }
        if (found == null) {
            detachController();
            setShown(false);
            return;
        }
        if (activeController == null || !found.getSessionToken().equals(activeController.getSessionToken())) {
            detachController();
            activeController = found;
            activePkg = found.getPackageName();
            activeController.registerCallback(controllerCallback, handler);
        }
        renderController();
    }

    private void detachController() {
        if (activeController != null) {
            try {
                activeController.unregisterCallback(controllerCallback);
            } catch (RuntimeException ignored) {
            }
            activeController = null;
            activePkg = null;
        }
    }

    private void renderController() {
        if (activeController == null) {
            setShown(false);
            return;
        }
        PlaybackState state = activeController.getPlaybackState();
        MediaMetadata meta = activeController.getMetadata();
        int st = state != null ? state.getState() : PlaybackState.STATE_NONE;
        boolean hasTrack = meta != null && !TextUtils.isEmpty(meta.getString(MediaMetadata.METADATA_KEY_TITLE));
        boolean pausedGrace = (st == PlaybackState.STATE_PAUSED)
                && (android.os.SystemClock.uptimeMillis() < keepPausedUntilMs);
        boolean validState = st == PlaybackState.STATE_PLAYING
                || st == PlaybackState.STATE_BUFFERING
                || pausedGrace;
        if (!hasTrack || !validState) {
            setShown(false);
            return;
        }

        CharSequence title = meta.getText(MediaMetadata.METADATA_KEY_TITLE);
        CharSequence artist = meta.getText(MediaMetadata.METADATA_KEY_ARTIST);
        if (TextUtils.isEmpty(artist)) artist = meta.getText(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
        if (TextUtils.isEmpty(artist)) artist = PKG_YANDEX_MUSIC.equals(activePkg) ? "Яндекс Музыка" : "Spotify";

        titleView.setText(title);
        artistView.setText(artist);
        btnPlayPause.setImageResource(st == PlaybackState.STATE_PLAYING
                ? R.drawable.ic_media_pause : R.drawable.ic_media_play);

        Bitmap art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (art == null) art = meta.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (art != null) {
            if (art != lastRawArt) {
                lastRawArt = art;
                lastRoundedArt = roundCorners(art, Math.round(11f * density));
            }
            artView.setImageBitmap(lastRoundedArt);
        } else {
            artView.setImageResource(R.drawable.ic_apps);
        }

        setShown(true);
    }

    private void setShown(boolean show) {
        if (container == null) return;
        if (shown == show && (show ? container.getVisibility() == View.VISIBLE : container.getVisibility() == View.GONE)) {
            return;
        }
        shown = show;
        container.animate().cancel();
        if (show) {
            syncPositionFromGrid();
            float targetAlpha = 1f - scrollFadeProgress;
            if (targetAlpha <= 0.01f) {
                container.setAlpha(0f);
                container.setVisibility(View.INVISIBLE);
            } else {
                container.setVisibility(View.VISIBLE);
                container.post(this::syncPositionFromGrid);
                container.animate().alpha(targetAlpha).setDuration(180L).start();
            }
        } else {
            container.animate().alpha(0f).setDuration(140L).withEndAction(() -> {
                if (!shown) container.setVisibility(View.GONE);
            }).start();
        }
    }

    private void hideImmediate() {
        shown = false;
        if (container != null) {
            container.animate().cancel();
            container.setAlpha(0f);
            container.setVisibility(View.GONE);
        }
    }

    private void openSpotifyApp() {
        String pkg = activePkg != null ? activePkg : PKG_SPOTIFY_TV;
        Intent launch = context.getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
        if (launch == null) launch = context.getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(launch);
        }
    }

    private static Bitmap roundCorners(Bitmap src, int radiusPx) {
        int size = Math.min(src.getWidth(), src.getHeight());
        if (size <= 0) return src;
        int target = Math.min(size, 140);
        Bitmap scaled = Bitmap.createScaledBitmap(src, target, target, true);
        Bitmap out = Bitmap.createBitmap(target, target, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        RectF rect = new RectF(0, 0, target, target);
        canvas.drawRoundRect(rect, radiusPx, radiusPx, paint);
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        canvas.drawBitmap(scaled, 0, 0, paint);
        if (scaled != src) scaled.recycle();
        return out;
    }
}
