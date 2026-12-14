package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.ZipFile;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

class BannerTitleTest {
    @Test
    void titleFitsInsideBannerAtFullAndHalfCutoff() {
        assertEquals(152, SectionBanner.positionFor(null).width(1f));
        assertEquals(76, SectionBanner.positionFor(null).width(.5f));
        assertEquals(SectionBanner.WIDTH, SectionBanner.TITLE_X + SectionBanner.positionFor(null).width(1f) + 3);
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
            assertEquals(new BakedTitle.Style("ABAB", start, start % 7, ink, null, null, null), detector.clean(frame));
            assertArrayEquals(new int[frame.length], frame);
        }
    }

    private BufferedImage font() throws Exception {
        try (var stream = getClass().getResourceAsStream("/assets/minecraft/textures/font/ascii.png")) {
            assertNotNull(stream);
            return ImageIO.read(stream);
        }
    }

    private BakedTitle vanillaFont() throws Exception {
        var detector = new BakedTitle();
        detector.addFont(font()::getRGB);
        return detector;
    }

    private void draw(int[] frame, String label, int x, int y, int color, int fromRow) throws Exception {
        var font = font();
        for (char c : label.toCharArray()) {
            if (c == ' ') {
                x += 4;
                continue;
            }
            int width = 0;
            for (int dx = 0; dx < 8; dx++) {
                for (int dy = 0; dy < 8; dy++) {
                    if (font.getRGB(c % 16 * 8 + dx, c / 16 * 8 + dy) >>> 24 == 0) continue;
                    if (dy >= fromRow) frame[(y + dy) * 160 + x + dx] = color;
                    width = dx + 1;
                }
            }
            x += width + 1;
        }
    }

    private int[] banner(String label, int x, int color) throws Exception {
        int[] frame = new int[160 * 16];
        Arrays.fill(frame, 0xFF332211);
        draw(frame, label, x, 4, color, 0);
        return frame;
    }

    @Test
    void standardLabelsOnFlatArtDoNotAcquireShadows() throws Exception {
        var detector = vanillaFont();
        for (String label : new String[]{"Engine Parts", "Rails", "Tools 42", "Cargo"}) {
            int[] frame = banner(label, 24, 0xFF1166FF);
            assertEquals(new BakedTitle.Style(label, 24, 4, 0xFF1166FF, null, null, null), detector.clean(frame));
            assertTrue(Arrays.stream(frame).allMatch(pixel -> pixel == 0xFF332211));
        }
    }

    @Test
    void rejectsPartialWordsAndCompetingLabels() throws Exception {
        var detector = vanillaFont();
        for (int x : new int[]{28, 32, 50}) {
            int[] frame = banner("Boilerworks", 5, -1);
            frame[4 * 160 + x] = -1;
            int[] original = frame.clone();
            assertNull(detector.clean(frame));
            assertArrayEquals(original, frame);
        }
        int[] competing = banner("Rails", 5, -1);
        draw(competing, "Tools", 96, 4, 0xFF888888, 0);
        int[] original = competing.clone();
        assertNull(detector.clean(competing));
        assertArrayEquals(original, competing);
    }

    @Test
    void disagreementAnywherePreservesEntireSheet() throws Exception {
        var detector = vanillaFont();
        int[] valid = banner("Cargo", 5, -1);
        int[] broken = valid.clone();
        broken[4 * 160 + 6] = 0xFF332211;
        assertFalse(Arrays.equals(broken, valid));
        for (int[] different : new int[][]{new int[valid.length], broken, banner("Cargo", 6, -1),
                banner("Cargo", 5, 0xFF998877), banner("Tools", 5, -1)}) {
            for (int index = 0; index < 3; index++) {
                int[][] sheet = {valid.clone(), valid.clone(), valid.clone()};
                sheet[index] = different.clone();
                assertNull(detector.clean(sheet));
                for (int i = 0; i < sheet.length; i++) assertArrayEquals(i == index ? different : valid, sheet[i]);
            }
        }
    }

    @Test
    void damagedShadowCannotLeaveFragmentsOrPartiallyCleanAnAnimation() throws Exception {
        int[] frame = banner("", 0, -1);
        draw(frame, "Rails", 6, 5, 0xFF000000, 0);
        draw(frame, "Rails", 5, 4, -1, 0);
        int[] damaged = frame.clone();
        int shadow = java.util.stream.IntStream.range(0, frame.length)
                .filter(i -> frame[i] == 0xFF000000).findFirst().orElseThrow();
        damaged[shadow] = 0xFF332211;
        var detector = vanillaFont();
        int[] original = frame.clone();
        int[] damagedOriginal = damaged.clone();
        assertNull(detector.clean(damaged));
        assertNull(detector.clean(frame, damaged));
        assertArrayEquals(original, frame);
        assertArrayEquals(damagedOriginal, damaged);
        assertEquals(0xFF000000, detector.clean(frame).shadow());
        assertTrue(Arrays.stream(frame).allMatch(pixel -> pixel == 0xFF332211));
    }

    @Test
    void matchingTitleOnChangingBackgroundCleansEveryFrame() throws Exception {
        int[][] frames = new int[12][160 * 16];
        int[][] backgrounds = new int[frames.length][];
        for (int i = 0; i < frames.length; i++) {
            for (int j = 0; j < frames[i].length; j++) frames[i][j] = 0xFF002200 + i + (j % 160);
            backgrounds[i] = frames[i].clone();
            draw(frames[i], "Cargo", 5, 4, -1, 0);
        }
        assertEquals("Cargo", vanillaFont().clean(frames).text());
        for (int i = 0; i < frames.length; i++) assertArrayEquals(backgrounds[i], frames[i]);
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
            var style = detector.clean(frame);
            assertEquals(new BakedTitle.Style("Boilerworks", 4, 4, 0xFFFFF6AA, 0xFFF9D986, 5f / 9, 0xFF000000), style);
            int removed = 0;
            for (int i = 0; i < frame.length; i++) {
                if (frame[i] == original[i]) continue;
                removed++;
                assertTrue(i % 160 >= 4 && i % 160 < 62 && i / 160 >= 4 && i / 160 < 12);
            }
            assertEquals(235, removed);
            assertNull(detector.clean(frame));

            var position = SectionBanner.positionFor(style);
            draw(frame, style.text(), position.x() + 1, position.y() + 1, style.shadow(), 0);
            draw(frame, style.text(), position.x(), position.y(), style.primary(), 0);
            draw(frame, style.text(), position.x(), position.y(), style.secondary(), Math.round(style.split() * 9));
            assertArrayEquals(original, frame);
        }
    }
}
