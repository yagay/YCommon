package com.yagay.common.media;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Media3 Player adapter for YMediaQueue with chapter seeking and sleep-timer pause.
 * Media3 is compileOnly; hosts that use this class must add media3-common/exoplayer at runtime. */
public final class YMedia3Adapter implements AutoCloseable {
    private final Player player;
    private final YMediaQueue queue;
    private final YMediaSleepTimer sleepTimer;

    public YMedia3Adapter(Player player, YMediaQueue queue) {
        this.player = Objects.requireNonNull(player, "player");
        this.queue = Objects.requireNonNull(queue, "queue");
        this.sleepTimer = new YMediaSleepTimer();
    }

    public Player player() { return player; }
    public YMediaQueue queue() { return queue; }

    /** Replace the player's media items and optionally prepare; preserves current index and start position. */
    public void applyQueue(boolean prepare) {
        List<YMediaQueue.Item> items = queue.items();
        List<MediaItem> mediaItems = new ArrayList<>();
        for (YMediaQueue.Item item : items) {
            MediaMetadata.Builder metadata = new MediaMetadata.Builder();
            if (!item.title().isEmpty()) metadata.setTitle(item.title());
            if (!item.artist().isEmpty()) metadata.setArtist(item.artist());
            mediaItems.add(new MediaItem.Builder().setMediaId(item.id()).setUri(item.uri())
                .setMediaMetadata(metadata.build()).build());
        }
        int index = Math.max(0, queue.currentIndex());
        long position = queue.currentItem() == null ? 0 : queue.currentItem().startPositionMillis();
        player.setMediaItems(mediaItems, index, position);
        if (prepare) player.prepare();
    }

    public void play() { player.play(); }
    public void pause() { player.pause(); }
    public void stop() { player.stop(); }
    public void seekTo(long positionMillis) { player.seekTo(Math.max(0, positionMillis)); }

    public boolean seekToChapter(int chapterIndex) {
        YMediaQueue.Item item = queue.currentItem();
        if (item == null || chapterIndex < 0 || chapterIndex >= item.chapters().size()) return false;
        long position = item.startPositionMillis() + item.chapters().get(chapterIndex).startMillis();
        player.seekTo(position);
        return true;
    }

    public boolean nextChapter() {
        YMediaQueue.Item item = queue.currentItem();
        if (item == null) return false;
        long position = Math.max(0, player.getCurrentPosition() - item.startPositionMillis());
        Long next = queue.nextChapterStart(position);
        if (next == null) return false;
        player.seekTo(item.startPositionMillis() + next);
        return true;
    }

    public boolean previousChapter() {
        YMediaQueue.Item item = queue.currentItem();
        if (item == null) return false;
        long position = Math.max(0, player.getCurrentPosition() - item.startPositionMillis());
        Long previous = queue.previousChapterStart(position);
        if (previous == null) return false;
        player.seekTo(item.startPositionMillis() + previous);
        return true;
    }

    /** Starts a sleep timer that pauses this player when it expires. */
    public void startSleepTimer(long durationMillis, Runnable onExpired) {
        sleepTimer.start(durationMillis, () -> {
            player.pause();
            if (onExpired != null) onExpired.run();
        });
    }

    public boolean cancelSleepTimer() { return sleepTimer.cancel(); }
    public boolean sleepTimerActive() { return sleepTimer.active(); }
    public long sleepTimerRemainingMillis() { return sleepTimer.remainingMillis(); }

    @Override public void close() {
        sleepTimer.close();
        player.release();
    }
}
