package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

class UpdateCheckTest {
    private static final String FEED = "[" + String.join(",",
            entry("2.2", "release", "\"two\""), entry("2.10", "release", "\"ten\""),
            entry("2.1", "beta", "\"beta\""), entry("2.0", "release", "null")) + "]";

    private static String entry(String version, String type, String changelog) {
        return "{\"version_number\":\"" + version + "\",\"version_type\":\"" + type + "\",\"changelog\":" + changelog
                + ",\"loaders\":[\"neoforge\"],\"game_versions\":[\"1.21.1\"]}";
    }

    private static List<UpdateCheck.Release> newer(String installed) {
        return UpdateCheck.newer("crt", FEED, "1.21.1", installed);
    }

    @Test
    void listsEveryReleaseNewerThanInstalled() {
        assertEquals(List.of("2.10", "2.2"), newer("2.0").stream().map(UpdateCheck.Release::version).toList());
        assertTrue(newer("2.10").isEmpty());
        assertTrue(UpdateCheck.newer("crt", "nope", "1.21.1", "2.0").isEmpty());
        assertTrue(UpdateCheck.newer("crt", null, "1.21.1", "2.0").isEmpty());
    }

    @Test
    void notesJoinSkippedVersions() {
        assertEquals("# 2.10\nten\n\n# 2.2\ntwo", UpdateCheck.notes(newer("2.0")));
        assertEquals("ten", UpdateCheck.notes(newer("2.2")));
        assertEquals("", UpdateCheck.notes(List.of(new UpdateCheck.Release("crt", "2.0", null))));
    }

    private static List<String> found(String number, String installed) {
        return UpdateCheck.newer("crt", "[" + entry(number, "release", "null") + "]", "1.21.1", installed)
                .stream().map(UpdateCheck.Release::version).toList();
    }

    @Test
    void ignoresLeadingVAndMinecraftVersion() {
        for (String number : List.of("2.1", "v2.1", "V2.1", "2.1-1.21.1", "2.1+1.21.1", "2.1+mc1.21.1",
                "1.21.1-2.1", "mc1.21.1-v2.1", "v2.1-1.21.1")) {
            assertEquals(List.of("2.1"), found(number, "2.0"), number);
            assertEquals(List.of(), found(number, "2.1"), number);
            assertEquals(List.of(), found(number, "2.2"), number);
        }
        assertEquals(List.of(), found("2.1", "2.1-1.21.1"));
    }

    @Test
    void keepsTheRestOfTheVersion() {
        assertEquals("2.1-hotfix", UpdateCheck.plainVersion("2.1-hotfix-1.21.1", "1.21.1"));
        assertEquals("2.1-1.21.10", UpdateCheck.plainVersion("2.1-1.21.10", "1.21.1"));
        assertEquals("1.21.1", UpdateCheck.plainVersion("1.21.1", "1.21.1"));
        assertEquals("1.21.1.2", UpdateCheck.plainVersion("1.21.1.2", "1.21.1"));
        assertEquals("vNext", UpdateCheck.plainVersion("vNext", "1.21.1"));
    }
}
