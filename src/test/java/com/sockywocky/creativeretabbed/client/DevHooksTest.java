package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.*;

import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DevHooksTest {

    @AfterEach
    void backOnline() {
        RemoteFetch.setOffline(false);
    }

    @Test
    void offlineFailsEveryRequestWithoutTouchingFiles(@TempDir Path dir) {
        RemoteFetch.setOffline(true);
        HttpClient client = HttpClient.newHttpClient();
        Path target = dir.resolve("banner.png");
        assertNull(RemoteFetch.fetchManifest(client, "https://example.invalid/a.json", null, "test"));
        assertFalse(RemoteFetch.downloadPng(client, "https://example.invalid/a.png", target, "test"));
        assertFalse(Files.exists(target));
    }

    @Test
    void namedThemeIgnoresTheDate() {
        TitleThemeSet set = TitleThemeSet.parse("""
                {"themes":[{"id":"spooky","from":"10-01","to":"11-01","title":"{title}!"}]}""");
        assertNotNull(set);
        assertNull(set.active(LocalDate.of(2026, 6, 1)));
        assertEquals("spooky", set.named("Spooky").id());
        assertNull(set.named("none"));
    }

    @Test
    void sampleNotesHaveTheAskedLength() {
        assertEquals(4, UpdateCheck.sampleNotes(3).lines().count());
        assertEquals(41, UpdateCheck.sampleNotes(40).lines().count());
    }
}
