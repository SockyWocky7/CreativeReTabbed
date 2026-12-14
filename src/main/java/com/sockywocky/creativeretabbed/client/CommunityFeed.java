package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

import com.sockywocky.creativeretabbed.AtomicFiles;
import com.sockywocky.creativeretabbed.Links;
import com.sockywocky.creativeretabbed.ReTabbed;

final class CommunityFeed {
    private CommunityFeed() {}

    record Source(String url, boolean legacy) {
        String key() {
            return (legacy ? "cao:" : "crt:") + Integer.toHexString(url.hashCode());
        }
    }

    record Result<T>(RemoteFetch.FetchResult response, T data, Source source) {
        void saveValidator(Path file, boolean complete) throws IOException {
            String tag = complete && response.etag() != null ? response.etag() : "";
            AtomicFiles.writeString(file, source.key() + "\n" + tag);
        }
    }

    static List<Source> sources(String configured, String path) {
        List<Source> sources = new ArrayList<>();
        if (!configured.equalsIgnoreCase(Links.CAO_CDN + path)
                && !configured.equalsIgnoreCase(Links.CAO_RAW + path)
                && !configured.equals(Links.CDN + path) && !configured.equals(Links.RAW + path)) {
            sources.add(new Source(configured, false));
        }
        sources.add(new Source(Links.CDN + path, false));
        sources.add(new Source(Links.RAW + path, false));
        sources.add(new Source(Links.CAO_CDN + path, true));
        sources.add(new Source(Links.CAO_RAW + path, true));
        return sources;
    }

    static final class Images {
        private final HttpClient client;
        private final String base;
        private final String mirror;
        private final String path;
        private final Function<byte[], Map<String, Integer>> versions;
        private Map<String, Integer> old;

        Images(HttpClient client, String base, String path, Function<byte[], Map<String, Integer>> versions) {
            this.client = client;
            this.base = base;
            this.path = path;
            this.versions = versions;
            String folder = path.substring(0, path.lastIndexOf('/') + 1);
            if (base.equals(Links.CDN + folder)) mirror = Links.RAW + folder;
            else if (base.equals(Links.RAW + folder)) mirror = Links.CDN + folder;
            else if (base.equals(Links.CAO_CDN + folder)) mirror = Links.CAO_RAW + folder;
            else if (base.equals(Links.CAO_RAW + folder)) mirror = Links.CAO_CDN + folder;
            else mirror = null;
        }

        boolean download(String name, int version, Path target, String label) {
            if (RemoteFetch.downloadPng(client, base + name, target, label)) return true;
            if (mirror == null || Thread.currentThread().isInterrupted()) return false;
            if (RemoteFetch.downloadPng(client, mirror + name, target, label)) return true;
            if (base.startsWith(Links.CAO_CDN) || base.startsWith(Links.CAO_RAW)
                    || Thread.currentThread().isInterrupted()) return false;
            if (old == null) {
                var manifest = RemoteFetch.fetchWithFallback(client, Links.CAO_CDN + path,
                        Links.CAO_RAW + path, null, "CAO " + label);
                old = manifest == null || manifest.notModified() ? Map.of() : versions.apply(manifest.body());
            }
            if (!Integer.valueOf(version).equals(old.get(name))) return false;
            String file = path.substring(0, path.lastIndexOf('/') + 1) + name;
            return RemoteFetch.downloadPng(client, Links.CAO_CDN + file, target, label)
                    || RemoteFetch.downloadPng(client, Links.CAO_RAW + file, target, label);
        }
    }

    static <T> Result<T> fetch(HttpClient client, List<Source> sources, Path validator, T saved,
            Function<byte[], T> parse, Predicate<T> usable, String label) {
        boolean cached = saved != null && usable.test(saved);
        String previous = cached ? RemoteFetch.readEtag(validator, label) : null;
        for (Source source : sources) {
            if (Thread.currentThread().isInterrupted()) return null;
            if (source.legacy() && cached && (previous == null || !previous.startsWith("cao:"))) {
                return null;
            }
            String prefix = source.key() + "\n";
            String tag = previous != null && previous.startsWith(prefix) ? previous.substring(prefix.length()) : null;
            var response = RemoteFetch.fetchManifest(client, source.url(), tag, label);
            if (response == null) continue;
            if (response.notModified() && (tag == null || tag.isBlank())) continue;
            T data = response.notModified() ? saved : parse.apply(response.body());
            if (data == null || !usable.test(data)) continue;
            if (source.legacy()) ReTabbed.LOGGER.debug("[CRT] Using CAO fallback for {}", label);
            return new Result<>(response, data, source);
        }
        return null;
    }
}
