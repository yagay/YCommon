package com.yagay.common.media;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;

/** Audio focus wrapper for app-owned media playback. Requests are explicit; callers decide
 * whether to pause, duck or abandon on transient/permanent focus loss. */
public final class YMediaAudioFocus implements AutoCloseable {
    public interface Listener {
        void onFocusGained();
        void onFocusLost(boolean transientLoss);
        default void onFocusDucked() {}
    }

    private final AudioManager manager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AudioFocusRequest request;
    private boolean requested;
    private boolean focused;
    private Listener listener;

    public YMediaAudioFocus(Context context, AudioAttributes attributes, Listener listener) {
        if (context == null) throw new IllegalArgumentException("context");
        if (attributes == null) throw new IllegalArgumentException("attributes");
        this.listener = listener;
        this.manager = context.getApplicationContext().getSystemService(AudioManager.class);
        if (manager == null) throw new IllegalStateException("audio manager unavailable");
        this.request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setAcceptsDelayedFocusGain(false)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(this::onFocusChange, handler)
            .build();
    }

    public boolean requestFocus() {
        if (manager == null) return false;
        int result = manager.requestAudioFocus(request);
        requested = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        focused = requested;
        if (requested && listener != null) listener.onFocusGained();
        return requested;
    }

    public void abandonFocus() {
        if (manager != null && requested) manager.abandonAudioFocusRequest(request);
        requested = false;
        focused = false;
    }

    public boolean isFocused() { return focused; }
    public boolean isRequested() { return requested; }

    private void onFocusChange(int change) {
        if (change == AudioManager.AUDIOFOCUS_LOSS) {
            focused = false;
            requested = false;
            if (listener != null) listener.onFocusLost(false);
        } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            focused = false;
            if (listener != null) listener.onFocusLost(true);
        } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
            if (listener != null) listener.onFocusDucked();
        } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
            focused = true;
            if (listener != null) listener.onFocusGained();
        }
    }

    @Override public void close() { abandonFocus(); }
}
