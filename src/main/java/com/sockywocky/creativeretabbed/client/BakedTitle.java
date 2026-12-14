package com.sockywocky.creativeretabbed.client;

import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.IntBinaryOperator;

final class BakedTitle {
    private static final int W = SectionBanner.WIDTH;
    private static final int H = SectionBanner.HEIGHT;
    private final Map<Long, Character> glyphs = new HashMap<>();

    record Style(String text, int x, int y, int primary, Integer secondary, Float split, Integer shadow) {}

    void addFont(IntBinaryOperator pixels) {
        for (int c = 33; c < 127; c++) {
            long glyph = 0;
            for (int x = 0; x < 8; x++) {
                int column = 0;
                for (int y = 0; y < 8; y++) {
                    if (pixels.applyAsInt(c % 16 * 8 + x, c / 16 * 8 + y) >>> 24 != 0) column |= 1 << y;
                }
                if (column != 0) glyph = glyph << 8 | column;
            }
            if (glyph != 0) glyphs.putIfAbsent(glyph, (char) c);
        }
    }

    Style clean(int[]... frames) {
        if (frames.length == 0) return null;
        Plan plan = detect(frames[0]);
        if (plan == null) return null;
        for (int i = 1; i < frames.length; i++) {
            if (!plan.equals(detect(frames[i]))) return null;
        }
        for (int[] frame : frames) plan.erase(frame);
        return plan.style();
    }

    private Plan detect(int[] frame) {
        if (glyphs.isEmpty()) return null;
        Map<Integer, Integer> counts = new HashMap<>();
        for (int color : frame) {
            if (color >>> 24 == 255) counts.merge(color, 1, Integer::sum);
        }
        Set<Match> matches = new HashSet<>();
        for (var entry : counts.entrySet()) {
            if (entry.getValue() >= 24) scan(frame, entry.getKey(), entry.getKey(), entry.getValue(), matches);
        }

        Map<Long, Integer> transitions = new HashMap<>();
        Set<Long> scanned = new HashSet<>();
        for (int y = 1; y < H; y++) {
            transitions.clear();
            for (int x = 0; x < W; x++) {
                int a = frame[(y - 1) * W + x], b = frame[y * W + x];
                if (a == b || counts.getOrDefault(a, 0) + counts.getOrDefault(b, 0) < 24
                        || a >>> 24 != 255 || b >>> 24 != 255) continue;
                long pair = (long) Math.min(a, b) << 32 | Integer.toUnsignedLong(Math.max(a, b));
                if (transitions.merge(pair, 1, Integer::sum) == 3 && scanned.add(pair)) {
                    scan(frame, a, b, counts.get(a) + counts.get(b), matches);
                }
            }
        }
        return matches.size() == 1 ? matches.iterator().next().plan(frame) : null;
    }

    private void scan(int[] frame, int a, int b, int totalInk, Set<Match> matches) {
        int[] columns = new int[W];
        StringBuilder text = new StringBuilder();
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int pixel = frame[y * W + x];
                columns[x] = columns[x] >>> 1 | (pixel == a || pixel == b ? 128 : 0);
            }
            if (y < 7) continue;
            int start = -1, end = 0, letters = 0, ink = 0;
            long first = 0;
            boolean varied = false;
            text.setLength(0);
            for (int x = 0; x < W;) {
                if (columns[x] == 0) {
                    x++;
                    continue;
                }
                int left = x;
                long glyph = 0;
                while (x < W && columns[x] != 0) glyph = glyph << 8 | columns[x++];
                Character letter = x - left > 8 ? null : glyphs.get(glyph);
                if (letter == null) break;
                if (start < 0) {
                    start = left;
                    first = glyph;
                } else if (left - end == 5) {
                    text.append(' ');
                } else if (left - end != 1) {
                    break;
                }
                text.append(letter);
                end = x;
                if (Character.isLetterOrDigit(letter)) letters++;
                ink += Long.bitCount(glyph);
                varied |= first != glyph;
            }
            if (letters >= 3 && varied && ink == totalInk) {
                Match candidate = new Match(start, end, y - 7, a, b, text.toString());
                if (candidate.style(frame) != null) matches.add(candidate);
            }
        }
    }

    private record Match(int left, int right, int top, int a, int b, String text) {
        boolean foreground(int color) {
            return color == a || color == b;
        }

        Style style(int[] frame) {
            int primary = 0, secondary = 0, split = 0;
            for (int y = 0; y < 8; y++) {
                int rowColor = 0;
                for (int x = left; x < right; x++) {
                    int color = frame[(top + y) * W + x];
                    if (!foreground(color)) continue;
                    if (rowColor != 0 && rowColor != color) return null;
                    rowColor = color;
                    if (primary == 0) primary = color;
                    if (color != primary && secondary == 0) {
                        secondary = color;
                        split = y;
                    }
                    if (color != (secondary == 0 ? primary : secondary)) return null;
                }
            }
            if (a != b && secondary == 0) return null;
            return new Style(text, left, top, primary, secondary == 0 ? null : secondary, secondary == 0 ? null : split / 9f, null);
        }

        Plan plan(int[] frame) {
            Style colors = style(frame);
            BitSet ink = new BitSet(frame.length);
            for (int y = top; y < top + 8; y++) {
                for (int x = left; x < right; x++) {
                    int i = y * W + x;
                    if (foreground(frame[i])) ink.set(i);
                }
            }

            BitSet shadow = new BitSet(frame.length);
            Map<Integer, Integer> samples = new HashMap<>();
            for (int i = ink.nextSetBit(0); i >= 0; i = ink.nextSetBit(i + 1)) {
                if (i % W == W - 1 || i + W + 1 >= frame.length) return null;
                int next = i + W + 1;
                if (ink.get(next)) continue;
                shadow.set(next);
                samples.merge(frame[next], 1, Integer::sum);
            }
            Integer shadowColor = null;
            for (var sample : samples.entrySet()) {
                if (sample.getValue() * 4 < shadow.cardinality() * 3) continue;
                int color = sample.getKey();
                int contrast = 0, background = 0;
                for (int y = top; y < top + 8; y++) {
                    for (int x = left; x < right; x++) {
                        int i = y * W + x;
                        if (ink.get(i) || shadow.get(i)) continue;
                        background++;
                        if (frame[i] != color) contrast++;
                    }
                }
                if (contrast * 2 <= background) break;
                if (samples.size() != 1 || color >>> 24 != 255) return null;
                shadowColor = color;
                ink.or(shadow);
                break;
            }
            return new Plan(new Style(text, left, top, colors.primary, colors.secondary, colors.split, shadowColor), ink);
        }
    }

    private record Plan(Style style, BitSet mask) {
        void erase(int[] frame) {
            int above = style.y - 1;
            int below = style.y + 8 + (style.shadow == null ? 0 : 1);
            for (int i = mask.nextSetBit(0); i >= 0; i = mask.nextSetBit(i + 1)) {
                int y = i / W;
                int row = above >= 0 && (below >= H || y - above <= below - y) ? above : below;
                int alternate = row == above ? row - 1 : row + 1;
                if ((row - y) % 2 != 0 && alternate >= 0 && alternate < H) row = alternate;
                frame[i] = frame[row * W + i % W];
            }
        }
    }
}
