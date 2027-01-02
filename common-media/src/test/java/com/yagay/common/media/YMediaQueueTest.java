package com.yagay.common.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Test;

public class YMediaQueueTest {
    @Test public void queueNavigatesRepeatAndChapters() {
        YMediaQueue.Chapter first = new YMediaQueue.Chapter("Intro", 0);
        YMediaQueue.Chapter second = new YMediaQueue.Chapter("Main", 60_000);
        YMediaQueue.Item one = new YMediaQueue.Item("one", "https://example.test/one.mp3", "One", "Artist",
            180_000, Collections.singletonMap("User-Agent", "YCommon"), 0, Arrays.asList(second, first));
        YMediaQueue.Item two = YMediaQueue.Item.of("two", "https://example.test/two.mp3", "Two");
        YMediaQueue queue = new YMediaQueue();
        queue.add(one);
        queue.add(two);
        assertEquals(2, queue.size());
        assertEquals("one", queue.currentItem().id());
        assertEquals(2, queue.currentChapters().size());
        assertEquals("Intro", queue.currentChapters().get(0).title());
        assertEquals("Intro", queue.chapterAt(30_000).title());
        assertEquals("Main", queue.chapterAt(60_000).title());
        assertEquals(Long.valueOf(60_000), queue.nextChapterStart(0));
        assertNull(queue.nextChapterStart(60_000));
        assertEquals(Long.valueOf(0), queue.previousChapterStart(60_000));
        assertTrue(queue.next());
        assertEquals("two", queue.currentItem().id());
        assertFalse(queue.next());
        assertEquals("two", queue.currentItem().id());
        queue.setRepeatMode(YMediaQueue.RepeatMode.ALL);
        assertTrue(queue.next());
        assertEquals("one", queue.currentItem().id());
        queue.setRepeatMode(YMediaQueue.RepeatMode.ONE);
        assertTrue(queue.next());
        assertEquals("one", queue.currentItem().id());
        queue.setRepeatMode(YMediaQueue.RepeatMode.NONE);
        assertTrue(queue.move(0, 1));
        assertEquals("one", queue.currentItem().id());
        assertTrue(queue.remove(1));
        assertEquals(1, queue.size());
        queue.clear();
        assertNull(queue.currentItem());
        assertThrows(IllegalArgumentException.class, () -> new YMediaQueue.Item("bad id", "u", "t", "", -1,
            null, 0, null));
        assertThrows(IllegalArgumentException.class, () -> new YMediaQueue.Chapter("", 0));
    }

    @Test public void invalidReplaceKeepsExistingQueue() {
        YMediaQueue queue = new YMediaQueue();
        YMediaQueue.Item one = YMediaQueue.Item.of("one", "https://example.test/one.mp3", "One");
        queue.add(one);
        assertThrows(IllegalArgumentException.class, () -> queue.replace(Collections.singletonList(null)));
        assertEquals(1, queue.size());
        assertEquals("one", queue.currentItem().id());
    }

    @Test public void sleepTimerCancelsAndExpires() throws Exception {
        AtomicLong clock = new AtomicLong(1000);
        YMediaSleepTimer timer = new YMediaSleepTimer();
        try {
            timer.start(5000, () -> {});
            assertTrue(timer.active());
            long remaining = timer.remainingMillis();
            assertTrue(remaining > 4000 && remaining <= 5000);
            assertTrue(timer.cancel());
            assertFalse(timer.active());
            assertEquals(0, timer.remainingMillis());
            assertThrows(IllegalArgumentException.class, () -> timer.start(0, () -> {}));
            assertThrows(IllegalArgumentException.class, () -> timer.start(1000, null));
        } finally {
            timer.close();
        }
        CountDownLatch expired = new CountDownLatch(1);
        YMediaSleepTimer real = new YMediaSleepTimer();
        try {
            real.start(40, expired::countDown);
            assertTrue(expired.await(3, TimeUnit.SECONDS));
            assertFalse(real.active());
        } finally {
            real.close();
        }
    }
}
