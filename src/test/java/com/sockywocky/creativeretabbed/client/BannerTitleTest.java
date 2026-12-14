package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

class BannerTitleTest {
    @Test
    void titleFitsInsideBannerAtFullAndHalfCutoff() {
        assertEquals(152, SectionBanner.titleWidth(1f));
        assertEquals(76, SectionBanner.titleWidth(.5f));
        assertEquals(SectionBanner.WIDTH, SectionBanner.TITLE_X + SectionBanner.titleWidth(1f) + 3);
    }

    @Test
    void recognizesDifferentPositionsAndColors() {
        var detector = new BakedTitle();
        String[] letters = {"01011","10110","10111","11110","10110","10110","10111","00000"};
        detector.addFont((x, y) -> {
            int letter = y / 8 * 16 + x / 8;
            int column = x % 8 + (letter == 'A' ? 0 : 3);
            return (letter == 'A' && column < 3 || letter == 'B' && column < 5)
                    && letters[y % 8].charAt(column) == '1' ? -1 : 0;
        });
        for (int start : new int[]{2, 58, 110}) {
            int[] frame = new int[160 * 16];
            int ink = 0xFF00CC00 + start;
            for (int y = 0; y < 8; y++) {
                for (int x = 0; x < 5; x++) {
                    if (letters[y].charAt(x) == '0') continue;
                    int index = (start % 7 + y) * 160 + start + x + (x >= 3 ? 1 : 0);
                    frame[index] = frame[index + 7] = ink;
                }
            }
            assertEquals(new BakedTitle.Style("ABAB", ink, null, null, null), detector.clean(frame));
            assertArrayEquals(new int[frame.length], frame);
        }
    }

    private BakedTitle vanillaFont() throws Exception {
        var detector = new BakedTitle();
        try (var stream = getClass().getResourceAsStream("/assets/minecraft/textures/font/ascii.png")) {
            assertNotNull(stream);
            var font = ImageIO.read(stream);
            detector.addFont(font::getRGB);
        }
        return detector;
    }

    @Test
    void standardLabelsOnFlatArtDoNotAcquireShadows() throws Exception {
        var detector = vanillaFont();
        try (var stream = getClass().getResourceAsStream("/assets/minecraft/textures/font/ascii.png")) {
            var font = ImageIO.read(stream);
            for (String label : new String[]{"Engine Parts", "Rails", "Tools 42", "Cargo"}) {
                int[] frame = new int[160 * 16];
                java.util.Arrays.fill(frame, 0xFF332211);
                int[] background = frame.clone();
                int start = 24;
                for (char c : label.toCharArray()) {
                    if (c == ' ') {
                        start += 4;
                        continue;
                    }
                    int width = 0;
                    for (int x = 0; x < 8; x++) {
                        for (int y = 0; y < 8; y++) {
                            if (font.getRGB(c % 16 * 8 + x, c / 16 * 8 + y) >>> 24 == 0) continue;
                            frame[(y + 5) * 160 + start + x] = 0xFF1166FF;
                            width = x + 1;
                        }
                    }
                    start += width + 1;
                }
                assertEquals(new BakedTitle.Style(label, 0xFF1166FF, null, null, null), detector.clean(frame));
                assertArrayEquals(background, frame);
            }
        }
    }

    @Test
    void similarColorsAloneCannotTriggerCleanup() throws Exception {
        int[] frame = new int[160 * 16];
        for (int i = 0; i < frame.length; i++) frame[i] = i % 2 == 0 ? 0xFFAAF6FF : 0xFF000000;
        int[] original = frame.clone();
        assertNull(vanillaFont().clean(frame));
        assertArrayEquals(original, frame);
    }

    @Test
    void loconauticsLetteringAndShadowAreRemovedTogether() throws Exception {
        Path jar = Path.of("run/mods/loconautics-0.1.4BETA.jar");
        assumeTrue(Files.isRegularFile(jar));
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var entry = zip.getEntry("assets/loconautics/textures/gui/sprites/section_banner_boilerworks.png");
            var image = ImageIO.read(zip.getInputStream(entry));
            int[] frame = image.getRGB(1, 1, 160, 16, null, 0, 160);
            int[] original = frame.clone();
            var detector = vanillaFont();
            assertEquals(new BakedTitle.Style("Boilerworks", 0xFFFFF6AA, 0xFFF9D986, 5f / 9, 0xFF000000), detector.clean(frame));
            int removed = 0;
            for (int i = 0; i < frame.length; i++) {
                if (frame[i] == original[i]) continue;
                removed++;
                assertTrue(i % 160 >= 4 && i % 160 < 62 && i / 160 >= 4 && i / 160 < 12);
            }
            assertEquals(235, removed);
            assertNull(detector.clean(frame));
        }
    }
}
