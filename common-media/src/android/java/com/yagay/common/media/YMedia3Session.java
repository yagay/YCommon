package com.yagay.common.media;

import android.content.Context;
import androidx.media3.common.Player;
import androidx.media3.session.MediaSession;

/** Optional Media3 MediaSession host wrapper. Media3 is compileOnly; add media3-session and its
 * dependencies in the host. The host remains responsible for notification and service lifecycle. */
public final class YMedia3Session implements AutoCloseable {
    private final MediaSession session;

    public YMedia3Session(Context context, Player player, String sessionId) {
        if (context == null || player == null) throw new IllegalArgumentException("context and player");
        MediaSession.Builder builder = new MediaSession.Builder(context.getApplicationContext(), player);
        if (sessionId != null && !sessionId.trim().isEmpty()) builder.setId(sessionId.trim());
        this.session = builder.build();
    }

    public MediaSession session() { return session; }
    public Player player() { return session.getPlayer(); }

    @Override public void close() {
        try { session.release(); } catch (RuntimeException ignored) {}
    }
}
