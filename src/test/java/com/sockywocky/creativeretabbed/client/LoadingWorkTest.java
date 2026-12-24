package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class LoadingWorkTest {
    private static void busy(long millis) {
        long end = System.nanoTime() + millis * 1_000_000L;
        while (System.nanoTime() < end) {
            Thread.onSpinWait();
        }
    }

    @Test
    void slowWorkKeepsDrawing() {
        AtomicInteger frames = new AtomicInteger();
        LoadingWork.execute(frames::incrementAndGet, () -> {
            for (int i = 0; i < 40; i++) {
                busy(10);
                LoadingWork.pulse();
            }
        });
        assertTrue(frames.get() >= 8, "only " + frames.get() + " frames in 400 ms");
    }

    @Test
    void quickWorkDrawsNothingExtra() {
        AtomicInteger frames = new AtomicInteger();
        LoadingWork.execute(frames::incrementAndGet, LoadingWork::pulse);
        assertEquals(0, frames.get());
    }

    @Test
    void failedWorkStopsDrawing() {
        AtomicInteger frames = new AtomicInteger();
        assertThrows(IllegalStateException.class, () -> LoadingWork.execute(frames::incrementAndGet, () -> {
            throw new IllegalStateException();
        }));
        busy(50);
        LoadingWork.pulse();
        assertEquals(0, frames.get());
    }

    @Test
    void failedFrameDoesNotStopTheWork() {
        AtomicInteger steps = new AtomicInteger();
        LoadingWork.execute(() -> {
            throw new IllegalStateException();
        }, () -> {
            for (int i = 0; i < 3; i++) {
                busy(40);
                LoadingWork.pulse();
                steps.incrementAndGet();
            }
        });
        assertEquals(3, steps.get());
    }

    @Test
    void otherThreadsNeverDraw() {
        AtomicInteger frames = new AtomicInteger();
        LoadingWork.execute(frames::incrementAndGet, () -> {
            busy(50);
            Thread other = new Thread(LoadingWork::pulse);
            other.start();
            try {
                other.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        });
        assertEquals(0, frames.get());
    }
}
