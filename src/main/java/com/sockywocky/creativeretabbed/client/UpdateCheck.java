package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.regex.Pattern;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.SharedConstants;
import net.neoforged.fml.ModList;

import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;

public final class UpdateCheck {

    // Constants
    static final String CRT = "creative-re-tabbed";
    static final String CAO = "CKNIaFKn";
    private static final String API = "https://api.modrinth.com/v2/project/";
    private static final String LOADER = "neoforge";
    private static final String USER_AGENT = "SockyWocky7/creativeretabbed";
    private static final String NO_VERSION = "NONE";

    private static final AtomicBoolean STARTED = new AtomicBoolean();
    private static final Gson GSON = new Gson();

    // State
    private static volatile String latest;
    private static volatile String project = CRT;
    private static volatile String changelog = "";

    public static String pageUrl() {
        return "https://modrinth.com/mod/" + project;
    }

    // Construction
    private UpdateCheck() {}

    private record RemoteVersion(String version_number, String version_type, String[] game_versions, String[] loaders,
            String changelog) {}

    // Dev override version
    static final String FAKE_VERSION = "9.9.9";

    // Queries
    public static boolean available() {
        return latest != null || fakeAvailable();
    }

    public static String latestVersion() {
        return latest != null ? latest : fakeAvailable() ? FAKE_VERSION : null;
    }

    static boolean noticeShown() {
        return available() && !latestVersion().equals(Config.updateHidden());
    }

    static void hideNotice() {
        if (available()) {
            Config.setUpdateHidden(latestVersion());
        }
    }

    static String changelog() {
        return latest != null ? changelog : fakeAvailable() ? sampleNotes(40) : "";
    }

    static String sampleNotes(int lines) {
        StringBuilder out = new StringBuilder("### Added\n");
        for (int i = 1; i <= lines; i++) {
            out.append("- Sample change ").append(i).append(i % 5 == 0
                    ? " with enough extra text to wrap onto a second line in the popup\n" : "\n");
        }
        return out.toString();
    }

    private static boolean fakeAvailable() {
        return DevMode.isUnlocked() && Config.devFakeUpdate();
    }

    // Background check
    public static void syncAsync() {
        if (!Config.checkForUpdates()) {
            return;
        }
        RemoteFetch.startDaemon("creativeretabbed-update-check", UpdateCheck::sync, STARTED);
    }

    static void recheck() {
        STARTED.set(false);
        syncAsync();
    }

    private static void sync() {
        String installed = installedVersion();
        if (installed == null) {
            return;
        }
        String mcVersion = SharedConstants.getCurrentVersion().getName();
        Map<String, String> bodies = new HashMap<>();
        Release release = findRelease(id -> {
            String body = fetch(id, installed);
            bodies.put(id, body);
            return body;
        }, mcVersion);
        if (release == null) return;
        project = release.project();
        List<Release> newer = newer(project, bodies.get(project), mcVersion, installed);
        if (!newer.isEmpty()) {
            changelog = notes(newer);
            latest = newer.getFirst().version();
            ReTabbed.LOGGER.info("[CRT] update available on Modrinth: {} (installed {})",
                    latest, installed);
        }
    }

    // Network and parsing
    record Release(String project, String version, String changelog) {}

    static List<Release> newer(String project, String json, String mcVersion, String installed) {
        ArtifactVersion here = new DefaultArtifactVersion(plainVersion(installed, mcVersion));
        List<Release> out = new ArrayList<>();
        for (RemoteVersion version : compatible(json, mcVersion)) {
            String number = plainVersion(version.version_number(), mcVersion);
            if (new DefaultArtifactVersion(number).compareTo(here) > 0) {
                out.add(new Release(project, number, version.changelog()));
            }
        }
        out.sort((a, b) -> new DefaultArtifactVersion(b.version())
                .compareTo(new DefaultArtifactVersion(a.version())));
        return out;
    }

    static String plainVersion(String version, String mcVersion) {
        String plain = version.strip()
                .replaceAll("(?i)(^|[-+_ ])(mc|v)?" + Pattern.quote(mcVersion) + "(?=$|[-+_ ])", "")
                .replaceFirst("^[-+_ ]+", "")
                .replaceFirst("^[vV](?=\\d)", "");
        return plain.isEmpty() ? version : plain;
    }

    static String notes(List<Release> releases) {
        List<String> parts = new ArrayList<>();
        for (Release release : releases) {
            String text = release.changelog() == null ? "" : release.changelog().strip();
            parts.add(releases.size() == 1 ? text : "# " + release.version() + "\n" + text);
        }
        return String.join("\n\n", parts);
    }

    static Release findRelease(Function<String, String> request, String mcVersion) {
        for (String id : new String[]{CRT, CAO}) {
            String body = request.apply(id);
            if (body == null) continue;
            List<RemoteVersion> versions = compatible(body, mcVersion);
            if (!versions.isEmpty()) {
                RemoteVersion newest = versions.getFirst();
                return new Release(id, newest.version_number(), newest.changelog());
            }
        }
        return null;
    }

    private static String fetch(String id, String installed) {
        String url = API + id + "/version";
        if (RemoteFetch.offline()) {
            return null;
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", USER_AGENT + "/" + installed)
                    .GET()
                    .build();
            HttpResponse<String> response =
                    RemoteFetch.newClient().send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200 ? response.body() : null;
        } catch (IOException | InterruptedException | IllegalArgumentException e) {
            RemoteFetch.logNetworkFailure("update check", url, e);
            return null;
        }
    }

    private static List<RemoteVersion> compatible(String json, String mcVersion) {
        RemoteVersion[] versions;
        try {
            versions = GSON.fromJson(json, RemoteVersion[].class);
        } catch (JsonSyntaxException e) {
            ReTabbed.LOGGER.warn("[CRT] update check: unreadable version list", e);
            return List.of();
        }
        if (versions == null) {
            return List.of();
        }
        List<RemoteVersion> out = new ArrayList<>();
        for (RemoteVersion version : versions) {
            if (version == null || !"release".equals(version.version_type())
                    || version.version_number() == null || version.version_number().isBlank()) {
                continue;
            }
            if (contains(version.game_versions(), mcVersion) && contains(version.loaders(), LOADER)) {
                out.add(version);
            }
        }
        return out;
    }

    // Helpers
    private static boolean contains(String[] values, String wanted) {
        if (values == null) {
            return false;
        }
        for (String value : values) {
            if (wanted.equalsIgnoreCase(value)) {
                return true;
            }
        }
        return false;
    }

    private static String installedVersion() {
        return ModList.get().getModContainerById(ReTabbed.MODID)
                .map(container -> container.getModInfo().getVersion().toString())
                .filter(version -> !version.isBlank()
                        && !NO_VERSION.equalsIgnoreCase(version)
                        && !version.toUpperCase(Locale.ROOT).endsWith(NO_VERSION))
                .orElse(null);
    }
}
