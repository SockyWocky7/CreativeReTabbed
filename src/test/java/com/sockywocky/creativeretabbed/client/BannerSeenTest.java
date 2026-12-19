package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BannerSeenTest {
    @TempDir Path dir;

    @Test
    void unavailablePreviewDoesNotLeaveABadgeOrMarkItSeen() {
        BannerSeen history = new BannerSeen(dir.resolve("seen.json"));
        history.baseline(Set.of("original.png"));
        Set<String> files = Set.of("bad.png", "good.png");
        history.available(files);
        history.unavailable("bad.png");
        assertEquals(Set.of("good.png"), history.pending());
        history.hover("good.png");
        assertTrue(history.pending().isEmpty());
        history.available(files);
        assertEquals(Set.of("bad.png"), history.pending());
        history.saved().join();
    }

    @Test
    void firstManifestIncludesDelayedDownloads() {
        BannerSeen history = new BannerSeen(dir.resolve("seen.json"));
        history.baseline(Set.of());
        history.baseline(Set.of("early.png", "late.png"));
        history.available(Set.of("early.png"));
        assertTrue(history.pending().isEmpty());
        history.available(Set.of("early.png", "late.png", "new.png"));
        assertEquals(Set.of("new.png"), history.pending());
        history.saved().join();
    }

    @Test
    void hoverSurvivesRestartAndCacheRefreshWithoutAffectingOtherCredits() {
        Path file = dir.resolve("seen.json");
        BannerSeen art = new BannerSeen(file);
        BannerSeen text = new BannerSeen(dir.resolve("text.json"));
        Set<String> updated = Set.of("old.png", "one.png", "two.png", "three.png");
        for (BannerSeen history : new BannerSeen[]{art, text}) {
            history.baseline(Set.of("old.png"));
            history.baseline(updated);
            history.available(updated);
        }
        art.hover("one.png");
        art.hover("two.png");
        art.hover("one.png");
        art.available(Set.of());
        assertTrue(art.pending().isEmpty());
        art.available(updated);
        assertEquals(Set.of("three.png"), art.pending());
        assertEquals(3, text.pending().size());
        text.saved().join();
        art.saved().join();
        BannerSeen reopened = new BannerSeen(file);
        reopened.baseline(updated);
        reopened.available(updated);
        assertEquals(Set.of("three.png"), reopened.pending());
    }

    @Test
    void testModeMarksEverythingWithoutTouchingRealHistory() {
        BannerSeen history = new BannerSeen(dir.resolve("seen.json"));
        history.baseline(Set.of("old.png"));
        history.available(Set.of("old.png", "new.png"));
        history.test(Set.of("old.png", "new.png"));
        assertEquals(Set.of("old.png", "new.png"), history.pending());
        history.hover("new.png");
        assertEquals(Set.of("old.png"), history.pending());
        history.test(Set.of());
        assertFalse(history.testing());
        assertEquals(Set.of("new.png"), history.pending());
        history.saved().join();
    }

    @Test
    void visitingCreditsClearsTheSidebarButKeepsBannerTags() {
        Path file = dir.resolve("seen.json");
        BannerSeen history = new BannerSeen(file);
        history.baseline(Set.of("old.png"));
        history.available(Set.of("old.png", "one.png"));
        history.test(Set.of("old.png", "one.png"));
        assertEquals(2, history.unvisited());
        history.visit();
        assertEquals(0, history.unvisited());
        history.test(Set.of());
        assertEquals(1, history.unvisited());
        history.visit();
        assertEquals(0, history.unvisited());
        assertEquals(Set.of("one.png"), history.pending());
        history.saved().join();
        BannerSeen reopened = new BannerSeen(file);
        reopened.baseline(Set.of("old.png", "one.png", "two.png"));
        reopened.available(Set.of("old.png", "one.png"));
        assertEquals(0, reopened.unvisited());
        reopened.available(Set.of("old.png", "one.png", "two.png"));
        assertEquals(1, reopened.unvisited());
    }
}
