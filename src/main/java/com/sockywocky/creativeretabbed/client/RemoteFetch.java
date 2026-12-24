package com.sockywocky.creativeretabbed.client;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

import com.mojang.blaze3d.platform.NativeImage;

import com.sockywocky.creativeretabbed.AtomicFiles;
import com.sockywocky.creativeretabbed.ReTabbed;

public final class RemoteFetch {

    // State
    private static final AtomicBoolean NETWORK_FAILURE_LOGGED = new AtomicBoolean();
    private static volatile boolean offline;

    // Construction
    private RemoteFetch() {}

    // Dev outage switch
    static boolean offline() {
        return offline;
    }

    static void setOffline(boolean value) {
        offline = value;
    }

    // Failure logging
    public static void logNetworkFailure(String what, Object target, Throwable e) {
        if (NETWORK_FAILURE_LOGGED.compareAndSet(false, true)) {
            ReTabbed.LOGGER.warn("[CRT] could not reach {} ({}: {}); using cached copies. Further "
                    + "network failures this session are logged at DEBUG", target, e.getClass().getSimpleName(),
                    e.getMessage());
        }
        ReTabbed.LOGGER.debug("[CRT] {} failed: {}", what, target, e);
    }

    // Fetch result
    public record FetchResult(boolean notModified, byte[] body, String etag, String baseUrl) {}

    // Client and threads
    public static HttpClient newClient() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    private static int inFlight;
    private static Runnable deferredClear;

    static synchronized void clearWhenIdle(Runnable clear) {
        deferredClear = clear;
        runPendingClear();
    }

    static synchronized void runPendingClear() {
        if (inFlight == 0 && deferredClear != null) {
            Runnable clear = deferredClear;
            deferredClear = null;
            clear.run();
        }
    }

    static void startSync(String name, Runnable body, AtomicBoolean running) {
        startDaemon(name, () -> {
            try {
                body.run();
            } finally {
                running.set(false);
            }
        }, running);
    }

    public static synchronized void startDaemon(String threadName, Runnable body, AtomicBoolean guard) {
        if (!guard.compareAndSet(false, true)) {
            return;
        }
        Thread thread = new Thread(() -> {
            try {
                body.run();
            } finally {
                synchronized (RemoteFetch.class) {
                    inFlight--;
                }
            }
        }, threadName);
        thread.setDaemon(true);
        inFlight++;
        try {
            thread.start();
        } catch (RuntimeException | Error e) {
            inFlight--;
            guard.set(false);
            throw e;
        }
    }

    // Manifest fetching
    public static FetchResult fetchManifest(HttpClient client, String url, String etag, String logContext) {
        if (offline) {
            return null;
        }
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .GET();
            if (etag != null && !etag.isBlank()) {
                builder.header("If-None-Match", etag);
            }
            HttpResponse<byte[]> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
            String baseUrl = url.substring(0, url.lastIndexOf('/') + 1);
            if (response.statusCode() == 304) {
                return new FetchResult(true, null, etag, baseUrl);
            }
            if (response.statusCode() != 200) {
                return null;
            }
            String newEtag = response.headers().firstValue("ETag").orElse(null);
            return new FetchResult(false, response.body(), newEtag, baseUrl);
        } catch (IOException | InterruptedException | IllegalArgumentException e) {
            logNetworkFailure("fetching remote " + logContext, url, e);
            return null;
        }
    }

    public static FetchResult fetchWithFallback(HttpClient client, String primaryUrl, String fallbackUrl,
            String etag, String logContext) {
        FetchResult result = fetchManifest(client, primaryUrl, etag, logContext);
        if (result == null) {
            result = fetchManifest(client, fallbackUrl, etag, logContext);
        }
        return result;
    }

    // Image downloads
    static boolean downloadPng(HttpClient client, String url, Path target, String label) {
        if (offline) {
            return false;
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .GET()
                    .build();
            HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                ReTabbed.LOGGER.debug("[CRT] remote {} download failed ({}): {}", label, response.statusCode(), url);
                return false;
            }
            if (!isReadablePng(response.body())) {
                ReTabbed.LOGGER.debug("[CRT] remote {} is not a readable PNG, will retry: {}", label, url);
                return false;
            }
            writeAtomic(target, response.body());
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logNetworkFailure("remote " + label + " download", url, e);
            return false;
        } catch (IOException | IllegalArgumentException e) {
            logNetworkFailure("remote " + label + " download", url, e);
            return false;
        }
    }

    // Etag and file writing
    public static String readEtag(Path etagFile, String logContext) {
        try {
            if (Files.exists(etagFile)) {
                return Files.readString(etagFile, StandardCharsets.UTF_8).trim();
            }
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] failed to read cached {} etag", logContext, e);
        }
        return null;
    }

    public static boolean isReadablePng(byte[] bytes) {
        try (ByteArrayInputStream in = new ByteArrayInputStream(bytes);
                NativeImage ignored = NativeImage.read(in)) {
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    public static void writeAtomic(Path target, byte[] bytes) throws IOException {
        AtomicFiles.write(target, bytes);
    }
}
