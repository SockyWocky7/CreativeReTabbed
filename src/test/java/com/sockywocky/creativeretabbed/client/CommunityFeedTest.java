package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import com.sockywocky.creativeretabbed.Links;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CommunityFeedTest {
    @TempDir Path directory;

    @Test
    void oldDefaultsAlwaysStartWithCrtAndKeepCustomSources() {
        for (String path : List.of("banners/index.json", "banners/pools.json", "text_banners/index.json")) {
            var expected = List.of(Links.CDN + path, Links.RAW + path, Links.CAO_CDN + path, Links.CAO_RAW + path);
            for (String base : List.of(Links.CDN, Links.CAO_CDN, Links.CAO_RAW)) {
                assertEquals(expected, CommunityFeed.sources(base + path, path).stream()
                        .map(CommunityFeed.Source::url).toList());
            }
            String custom = "https://example.org/" + path;
            assertEquals(custom, CommunityFeed.sources(custom, path).getFirst().url());
        }
    }

    @Test
    void privateLaunchThenPublicationThenOutage() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var published = new AtomicBoolean();
        var oldRequests = new AtomicInteger();
        var notModified = new AtomicInteger();
        server.createContext("/", exchange -> {
            try (exchange) {
                String path = exchange.getRequestURI().getPath();
                if (path.equals("/primary")) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }
                boolean old = path.equals("/old");
                if (old) oldRequests.incrementAndGet();
                if ((old || published.get()) && "\"same\"".equals(exchange.getRequestHeaders().getFirst("If-None-Match"))) {
                    notModified.incrementAndGet();
                    exchange.sendResponseHeaders(304, -1);
                    return;
                }
                String value = old ? "legacy" : published.get() ? "current" : "";
                exchange.getResponseHeaders().add("ETag", "\"same\"");
                exchange.sendResponseHeaders(200, value.length());
                exchange.getResponseBody().write(value.getBytes(StandardCharsets.UTF_8));
            }
        });
        server.start();
        try (HttpClient client = RemoteFetch.newClient()) {
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            var sources = List.of(new CommunityFeed.Source(url + "/primary", false),
                    new CommunityFeed.Source(url + "/mirror", false), new CommunityFeed.Source(url + "/old", true));
            Path tag = directory.resolve("feed.etag");
            String cached = null;
            for (String expected : List.of("legacy", "legacy", "current", "current")) {
                published.set(expected.equals("current"));
                var feed = CommunityFeed.fetch(client, sources, tag, cached,
                        bytes -> new String(bytes, StandardCharsets.UTF_8), s -> !s.isBlank(), "test");
                assertNotNull(feed);
                assertEquals(expected, feed.data());
                cached = feed.data();
                feed.saveValidator(tag, true);
            }
            assertEquals(2, notModified.get());
            published.set(false);
            assertNull(CommunityFeed.fetch(client, sources, tag, cached,
                    bytes -> new String(bytes, StandardCharsets.UTF_8), s -> !s.isBlank(), "test"));
            assertEquals(2, oldRequests.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void feedCanRestartAfterCompletionButDoesNotOverlap() throws InterruptedException {
        var running = new AtomicBoolean();
        var started = new CountDownLatch(1);
        var finish = new CountDownLatch(1);
        var calls = new AtomicInteger();
        RemoteFetch.startSync("feed-test", () -> {
            calls.incrementAndGet();
            started.countDown();
            try {
                finish.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, running);
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS));
            RemoteFetch.startSync("feed-duplicate", calls::incrementAndGet, running);
        } finally {
            finish.countDown();
        }
        for (int i = 0; i < 500 && running.get(); i++) Thread.sleep(5);
        assertFalse(running.get());
        var restarted = new CountDownLatch(1);
        RemoteFetch.startSync("feed-restart", () -> {
            calls.incrementAndGet();
            restarted.countDown();
        }, running);
        assertTrue(restarted.await(5, TimeUnit.SECONDS));
        assertEquals(2, calls.get());
    }

    @Test
    void skipsPrereleasesAndUnclassifiedVersions() {
        String feed = """
                [
                  {"version_number":"4","loaders":["neoforge"],"game_versions":["1.21.1"]},
                  {"version_number":"3","version_type":"alpha","loaders":["neoforge"],"game_versions":["1.21.1"]},
                  {"version_number":"2","version_type":"beta","loaders":["neoforge"],"game_versions":["1.21.1"]},
                  {"version_number":"1","version_type":"release","loaders":["neoforge"],"game_versions":["1.21.1"]}
                ]
                """;
        assertEquals("1", UpdateCheck.findRelease(id -> feed, "1.21.1").version());
        assertNull(UpdateCheck.findRelease(id -> feed.replace("release", "beta"), "1.21.1"));
    }

    @Test
    void modrinthPrefersCompatibleCrtAndFallsBackToOriginalProject() {
        String release = """
                [{"version_number":"2.0","version_type":"release","loaders":["neoforge"],"game_versions":["1.21.1"]}]
                """;
        List<String> calls = new ArrayList<>();
        var crt = UpdateCheck.findRelease(id -> {
            calls.add(id);
            return release;
        }, "1.21.1");
        assertEquals(List.of(UpdateCheck.CRT), calls);
        assertEquals(UpdateCheck.CRT, crt.project());
        for (String unavailable : List.of("", "[]", release.replace("neoforge", "fabric"))) {
            var old = UpdateCheck.findRelease(id -> id.equals(UpdateCheck.CRT) ? unavailable : release, "1.21.1");
            assertEquals(UpdateCheck.CAO, old.project());
        }
        assertNull(UpdateCheck.findRelease(id -> null, "1.21.1"));
    }
}
