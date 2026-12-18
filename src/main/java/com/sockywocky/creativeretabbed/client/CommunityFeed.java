package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

import com.sockywocky.creativeretabbed.AtomicFiles;
import com.sockywocky.creativeretabbed.Links;

final class CommunityFeed {
    private CommunityFeed() {}

    record Source(String url) {
        String key() {
            return "crt:" + Integer.toHexString(url.hashCode());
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
        if (!configured.equals(Links.CDN + path) && !configured.equals(Links.RAW + path)
                && Links.RETIRED.stream().noneMatch(base -> configured.equalsIgnoreCase(base + path))) {
            sources.add(new Source(configured));
        }
        sources.add(new Source(Links.CDN + path));
        sources.add(new Source(Links.RAW + path));
        return sources;
    }

    static final class Images {
        private final HttpClient client;
        private final String base;
        private final String mirror;

        Images(HttpClient client, String base, String path) {
            this.client = client;
            this.base = base;
            String folder = path.substring(0, path.lastIndexOf('/') + 1);
            if (base.equals(Links.CDN + folder)) mirror = Links.RAW + folder;
            else if (base.equals(Links.RAW + folder)) mirror = Links.CDN + folder;
            else mirror = null;
        }

        boolean download(String name, Path target, String label) {
            if (RemoteFetch.downloadPng(client, base + name, target, label)) return true;
            if (mirror == null || Thread.currentThread().isInterrupted()) return false;
            return RemoteFetch.downloadPng(client, mirror + name, target, label);
        }
    }

    static <T> Result<T> fetch(HttpClient client, List<Source> sources, Path validator, T saved,
            Function<byte[], T> parse, Predicate<T> usable, String label) {
        boolean cached = saved != null && usable.test(saved);
        String previous = cached ? RemoteFetch.readEtag(validator, label) : null;
        for (Source source : sources) {
            if (Thread.currentThread().isInterrupted()) return null;
            String prefix = source.key() + "\n";
            String tag = previous != null && previous.startsWith(prefix) ? previous.substring(prefix.length()) : null;
            var response = RemoteFetch.fetchManifest(client, source.url(), tag, label);
            if (response == null) continue;
            if (response.notModified() && (tag == null || tag.isBlank())) continue;
            T data = response.notModified() ? saved : parse.apply(response.body());
            if (data == null || !usable.test(data)) continue;
            return new Result<>(response, data, source);
        }
        return null;
    }
}
