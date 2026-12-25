package de.raphi.create_trainsim.notification;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class NotificationQueueTest {
    @Test
    public void stacksWithoutOverlapAndExpiresIndependently() {
        NotificationQueue<String> queue = new NotificationQueue<>();
        queue.add("first", "first", 0, 2500, 200, 4, true);
        queue.add("second", "second", 300, 2500, 200, 4, true);
        List<NotificationQueue.Frame<String>> moving = queue.frames(400, 200, 4);
        assertEquals(1, moving.size());
        assertEquals("first", moving.get(0).value());
        assertEquals(0.5, moving.get(0).slot(), 1e-9);
        List<NotificationQueue.Frame<String>> stacked = queue.frames(600, 200, 4);
        assertEquals(2, stacked.size());
        assertEquals("second", stacked.get(0).value());
        assertEquals(0, stacked.get(0).slot(), 1e-9);
        assertEquals("first", stacked.get(1).value());
        assertEquals(1, stacked.get(1).slot(), 1e-9);
        assertEquals(1, queue.frames(3000, 200, 4).size());
        assertTrue(queue.frames(3500, 200, 4).isEmpty());
    }

    @Test
    public void rapidStackingKeepsRowsSeparateAndRespectsLimit() {
        NotificationQueue<Integer> queue = new NotificationQueue<>();
        for (int i = 0; i < 6; i++) queue.add("id" + i, i, i * 40, 2500, 200, 4, true);
        for (long now = 240; now <= 1000; now += 20) {
            List<NotificationQueue.Frame<Integer>> frames = queue.frames(now, 200, 4);
            assertTrue(frames.size() <= 4);
            for (int i = 1; i < frames.size(); i++) {
                assertTrue(frames.get(i).slot() - frames.get(i - 1).slot() >= 1 - 1e-9);
            }
        }
        List<NotificationQueue.Frame<Integer>> frames = queue.frames(1000, 200, 4);
        assertEquals(List.of(5, 4, 3, 2), frames.stream().map(NotificationQueue.Frame::value).toList());
    }

    @Test
    public void mergingRefreshesValueAndPreservesExitAnimation() {
        NotificationQueue<String> queue = new NotificationQueue<>();
        queue.add("throttle", "10", 0, 500, 100, 4, true);
        assertEquals(0.5, queue.frames(650, 100, 4).get(0).visibility(), 1e-9);
        queue.add("throttle", "20", 650, 500, 100, 4, true);
        List<NotificationQueue.Frame<String>> refreshed = queue.frames(650, 100, 4);
        assertEquals(1, refreshed.size());
        assertEquals("20", refreshed.get(0).value());
        assertEquals(0.5, refreshed.get(0).visibility(), 1e-9);
        assertEquals(1, queue.frames(750, 100, 4).get(0).visibility(), 1e-9);
        assertTrue(queue.frames(1350, 100, 4).isEmpty());
    }

    @Test
    public void mergingCanBeDisabled() {
        NotificationQueue<String> queue = new NotificationQueue<>();
        queue.add("throttle", "10", 0, 1000, 100, 4, false);
        queue.add("throttle", "20", 200, 1000, 100, 4, false);
        assertEquals(2, queue.frames(500, 100, 4).size());
        queue.clear();
        assertTrue(queue.isEmpty());
    }
}
