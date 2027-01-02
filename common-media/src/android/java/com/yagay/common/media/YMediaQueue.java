package com.yagay.common.media;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** App-level media queue with chapters, repeat/shuffle-friendly navigation and immutable snapshots.
 * Pure model; a Media3 adapter maps items to MediaItem and seeks within chapter offsets. */
public final class YMediaQueue {
    public enum RepeatMode { NONE, ONE, ALL }

    public record Chapter(String title, long startMillis) {
        public Chapter {
            if (title == null || title.trim().isEmpty() || title.length() > 200) throw new IllegalArgumentException("chapter title");
            if (startMillis < 0 || startMillis > 24L * 60 * 60 * 1000) throw new IllegalArgumentException("chapter start");
            title = title.trim();
        }
    }

    public record Item(String id, String uri, String title, String artist, long durationMillis,
                       Map<String, String> headers, long startPositionMillis, List<Chapter> chapters) {
        public Item {
            if (id == null || !id.matches("[A-Za-z0-9_.:-]{1,100}")) throw new IllegalArgumentException("item id");
            if (uri == null || uri.trim().isEmpty() || uri.length() > 4096) throw new IllegalArgumentException("item uri");
            if (title == null) title = "";
            if (title.length() > 300) title = title.substring(0, 300);
            if (artist == null) artist = "";
            if (artist.length() > 300) artist = artist.substring(0, 300);
            if (durationMillis < -1 || durationMillis > 7L * 24 * 60 * 60 * 1000) throw new IllegalArgumentException("duration");
            if (startPositionMillis < 0 || startPositionMillis > 7L * 24 * 60 * 60 * 1000)
                throw new IllegalArgumentException("start position");
            Map<String, String> copy = new LinkedHashMap<>();
            if (headers != null) {
                if (headers.size() > 32) throw new IllegalArgumentException("header limit");
                for (Map.Entry<String, String> entry : headers.entrySet()) {
                    String key = entry.getKey();
                    String value = entry.getValue();
                    if (key == null || !key.matches("[A-Za-z0-9!#$%&'*+.^_|~-]{1,128}") || value == null
                        || value.length() > 4096 || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0)
                        throw new IllegalArgumentException("header");
                    copy.put(key, value);
                }
            }
            headers = Collections.unmodifiableMap(copy);
            List<Chapter> chapterCopy = new ArrayList<>();
            if (chapters != null) {
                if (chapters.size() > 500) throw new IllegalArgumentException("chapter limit");
                chapterCopy.addAll(chapters);
                chapterCopy.sort(Comparator.comparingLong(Chapter::startMillis));
                for (int i = 1; i < chapterCopy.size(); i++) {
                    if (chapterCopy.get(i).startMillis() == chapterCopy.get(i - 1).startMillis())
                        throw new IllegalArgumentException("duplicate chapter start");
                }
                if (durationMillis > 0) {
                    for (Chapter chapter : chapterCopy) {
                        if (chapter.startMillis() > durationMillis) throw new IllegalArgumentException("chapter outside duration");
                    }
                }
            }
            chapters = Collections.unmodifiableList(chapterCopy);
        }

        public static Item of(String id, String uri, String title) {
            return new Item(id, uri, title, "", -1, Collections.emptyMap(), 0, Collections.emptyList());
        }
    }

    private final List<Item> items = new ArrayList<>();
    private int currentIndex = -1;
    private RepeatMode repeatMode = RepeatMode.NONE;
    private boolean shuffle;

    public YMediaQueue() {}

    public YMediaQueue(List<Item> initial) {
        replace(initial);
    }

    public synchronized void replace(List<Item> next) {
        List<Item> validated = new ArrayList<>();
        if (next != null) {
            if (next.size() > 1000) throw new IllegalArgumentException("queue limit");
            for (Item item : next) {
                if (item == null) throw new IllegalArgumentException("item");
                validated.add(item);
            }
        }
        items.clear();
        items.addAll(validated);
        currentIndex = items.isEmpty() ? -1 : 0;
    }

    public synchronized void add(Item item) {
        if (item == null) throw new IllegalArgumentException("item");
        if (items.size() >= 1000) throw new IllegalArgumentException("queue limit");
        items.add(item);
        if (currentIndex < 0) currentIndex = 0;
    }

    public synchronized boolean remove(int index) {
        if (index < 0 || index >= items.size()) return false;
        items.remove(index);
        if (items.isEmpty()) currentIndex = -1;
        else if (index < currentIndex) currentIndex--;
        else if (currentIndex >= items.size()) currentIndex = items.size() - 1;
        return true;
    }

    public synchronized boolean move(int from, int to) {
        if (from < 0 || from >= items.size() || to < 0 || to >= items.size()) return false;
        Item item = items.remove(from);
        items.add(to, item);
        if (currentIndex == from) currentIndex = to;
        else if (from < currentIndex && to >= currentIndex) currentIndex--;
        else if (from > currentIndex && to <= currentIndex) currentIndex++;
        return true;
    }

    public synchronized boolean select(int index) {
        if (index < 0 || index >= items.size()) return false;
        currentIndex = index;
        return true;
    }

    public synchronized void clear() {
        items.clear();
        currentIndex = -1;
    }

    public synchronized List<Item> items() { return Collections.unmodifiableList(new ArrayList<>(items)); }
    public synchronized int size() { return items.size(); }
    public synchronized int currentIndex() { return currentIndex; }

    public synchronized Item currentItem() {
        return currentIndex >= 0 && currentIndex < items.size() ? items.get(currentIndex) : null;
    }

    public synchronized List<Chapter> currentChapters() {
        Item item = currentItem();
        return item == null ? Collections.emptyList() : item.chapters();
    }

    public synchronized boolean hasNext() {
        if (items.isEmpty()) return false;
        if (repeatMode == RepeatMode.ONE || repeatMode == RepeatMode.ALL) return true;
        return currentIndex + 1 < items.size();
    }

    public synchronized boolean next() {
        if (items.isEmpty()) return false;
        if (repeatMode == RepeatMode.ONE) return true;
        if (currentIndex + 1 < items.size()) { currentIndex++; return true; }
        if (repeatMode == RepeatMode.ALL) { currentIndex = 0; return true; }
        return false;
    }

    public synchronized boolean previous() {
        if (items.isEmpty()) return false;
        if (repeatMode == RepeatMode.ONE) return true;
        if (currentIndex > 0) { currentIndex--; return true; }
        if (repeatMode == RepeatMode.ALL) { currentIndex = items.size() - 1; return true; }
        return false;
    }

    public synchronized boolean advanceAfterCompletion() { return next(); }

    public synchronized void setRepeatMode(RepeatMode mode) {
        repeatMode = mode == null ? RepeatMode.NONE : mode;
    }

    public synchronized RepeatMode repeatMode() { return repeatMode; }

    public synchronized void setShuffle(boolean enabled) { shuffle = enabled; }
    public synchronized boolean shuffle() { return shuffle; }

    /** Chapter containing the position, or null when there are no chapters before the position. */
    public synchronized Chapter chapterAt(long positionMillis) {
        Item item = currentItem();
        if (item == null) return null;
        Chapter found = null;
        for (Chapter chapter : item.chapters()) {
            if (chapter.startMillis() <= positionMillis) found = chapter;
            else break;
        }
        return found;
    }

    public synchronized Long nextChapterStart(long positionMillis) {
        Item item = currentItem();
        if (item == null) return null;
        for (Chapter chapter : item.chapters()) {
            if (chapter.startMillis() > positionMillis) return chapter.startMillis();
        }
        return null;
    }

    public synchronized Long previousChapterStart(long positionMillis) {
        Item item = currentItem();
        if (item == null) return null;
        Long found = null;
        for (Chapter chapter : item.chapters()) {
            if (chapter.startMillis() < positionMillis) found = chapter.startMillis();
            else break;
        }
        return found;
    }
}
