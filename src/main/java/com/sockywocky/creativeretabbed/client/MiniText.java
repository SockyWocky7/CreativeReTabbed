package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class MiniText {

    // Constants
    public static final int NO_COLOR = -1;
    public static final int BOLD = 1;
    public static final int ITALIC = 2;
    public static final int UNDERLINED = 4;
    public static final int STRIKETHROUGH = 8;
    public static final int OBFUSCATED = 16;
    public static final char LEAD = '';

    // Parsed run of text
    public record Span(String text, int rgb, int flags) {}

    // Named color table
    private static final Map<String, Integer> NAMED = Map.ofEntries(
            Map.entry("black", 0x000000),
            Map.entry("dark_blue", 0x0000AA),
            Map.entry("dark_green", 0x00AA00),
            Map.entry("dark_aqua", 0x00AAAA),
            Map.entry("dark_red", 0xAA0000),
            Map.entry("dark_purple", 0xAA00AA),
            Map.entry("gold", 0xFFAA00),
            Map.entry("gray", 0xAAAAAA),
            Map.entry("grey", 0xAAAAAA),
            Map.entry("dark_gray", 0x555555),
            Map.entry("dark_grey", 0x555555),
            Map.entry("blue", 0x5555FF),
            Map.entry("green", 0x55FF55),
            Map.entry("aqua", 0x55FFFF),
            Map.entry("red", 0xFF5555),
            Map.entry("light_purple", 0xFF55FF),
            Map.entry("yellow", 0xFFFF55),
            Map.entry("white", 0xFFFFFF));

    // Decoration tag table
    private static final Map<String, Integer> DECORATIONS = Map.ofEntries(
            Map.entry("bold", BOLD),
            Map.entry("b", BOLD),
            Map.entry("italic", ITALIC),
            Map.entry("i", ITALIC),
            Map.entry("em", ITALIC),
            Map.entry("underlined", UNDERLINED),
            Map.entry("u", UNDERLINED),
            Map.entry("strikethrough", STRIKETHROUGH),
            Map.entry("st", STRIKETHROUGH),
            Map.entry("obfuscated", OBFUSCATED),
            Map.entry("obf", OBFUSCATED));

    // Construction
    private MiniText() {}

    // Parsing
    public static List<Span> parse(String input) {
        return parse(input, 0);
    }

    public static List<Span> parse(String input, int leads) {
        Node root = tree(input == null ? "" : input, leads);
        List<Span> out = new ArrayList<>();
        render(root, NO_COLOR, 0, null, out);
        return merge(out);
    }

    // Leading colors split off
    public record Led(int[] leadColors, List<Span> spans) {}

    public static Led parseLed(String input, int leads) {
        List<Span> spans = parse(input, leads);
        int[] colors = new int[leads];
        Arrays.fill(colors, NO_COLOR);
        int found = 0;
        List<Span> rest = new ArrayList<>(spans.size());
        for (Span span : spans) {
            String text = span.text();
            int cut = 0;
            while (found < leads && cut < text.length() && text.charAt(cut) == LEAD) {
                colors[found++] = span.rgb();
                cut++;
            }
            if (cut < text.length()) {
                rest.add(cut == 0 ? span : new Span(text.substring(cut), span.rgb(), span.flags()));
            }
        }
        return new Led(colors, rest);
    }

    public static String plain(String input) {
        StringBuilder text = new StringBuilder();
        for (Span span : parse(input)) {
            text.append(span.text());
        }
        return text.toString();
    }

    // Helper types
    private interface Colorizer {
        int at(int index);
    }

    // Tag tree node
    private static final class Node {
        final String name;
        final String[] args;
        final String text;
        final List<Node> children = new ArrayList<>();
        final Node parent;

        Node(Node parent, String name, String[] args) {
            this.parent = parent;
            this.name = name;
            this.args = args;
            this.text = null;
        }

        Node(Node parent, String text) {
            this.parent = parent;
            this.name = null;
            this.args = null;
            this.text = text;
        }
    }

    private static final class Counter {
        int index;
    }

    // Tree building
    private static Node tree(String input, int leads) {
        Node root = new Node(null, "", new String[0]);
        Node current = root;
        StringBuilder text = new StringBuilder();
        int pending = leads;
        int i = 0;
        while (i < input.length()) {
            char c = input.charAt(i);
            if (c == '\\' && i + 1 < input.length() && (input.charAt(i + 1) == '<' || input.charAt(i + 1) == '\\')) {
                pending = lead(text, pending);
                text.append(input.charAt(i + 1));
                i += 2;
                continue;
            }
            if (c == '<') {
                int close = input.indexOf('>', i + 1);
                if (close > i + 1) {
                    String body = input.substring(i + 1, close);
                    Node next = applyTag(current, body, text);
                    if (next != null) {
                        current = next;
                        i = close + 1;
                        continue;
                    }
                }
            }
            pending = lead(text, pending);
            text.append(c);
            i++;
        }
        lead(text, pending);
        flush(current, text);
        return root;
    }

    private static int lead(StringBuilder text, int pending) {
        for (int n = 0; n < pending; n++) {
            text.append(LEAD);
        }
        return 0;
    }

    private static Node applyTag(Node current, String body, StringBuilder text) {
        if (body.startsWith("/")) {
            String name = body.substring(1).split(":", 2)[0].toLowerCase(Locale.ROOT);
            for (Node open = current; open != null && open.parent != null; open = open.parent) {
                if (sameTag(open.name, name)) {
                    flush(current, text);
                    return open.parent;
                }
            }
            return null;
        }
        String[] parts = body.split(":");
        if (parts.length == 0) {
            return null;
        }
        String name = parts[0].toLowerCase(Locale.ROOT);
        String[] args = new String[parts.length - 1];
        System.arraycopy(parts, 1, args, 0, args.length);
        if (name.equals("reset")) {
            flush(current, text);
            Node root = current;
            while (root.parent != null) {
                root = root.parent;
            }
            return root;
        }
        if (!known(name, args)) {
            return null;
        }
        flush(current, text);
        Node child = new Node(current, name, args);
        current.children.add(child);
        return child;
    }

    // Tag helpers
    private static boolean sameTag(String open, String closing) {
        if (open.equals(closing)) {
            return true;
        }
        Integer a = DECORATIONS.get(strip(open));
        Integer b = DECORATIONS.get(strip(closing));
        if (a != null && a.equals(b)) {
            return true;
        }
        if (isColorTag(open) && (isColorTag(closing) || closing.equals("color") || closing.equals("colour")
                || closing.equals("c"))) {
            return true;
        }
        return false;
    }

    private static boolean isColorTag(String name) {
        return name.equals("color") || name.equals("colour") || name.equals("c") || name.startsWith("#")
                || NAMED.containsKey(name);
    }

    private static String strip(String name) {
        return name.startsWith("!") ? name.substring(1) : name;
    }

    private static boolean known(String name, String[] args) {
        if (DECORATIONS.containsKey(strip(name))) {
            return true;
        }
        if (name.startsWith("#")) {
            return parseColor(name) != null;
        }
        if (NAMED.containsKey(name)) {
            return true;
        }
        if (name.equals("color") || name.equals("colour") || name.equals("c")) {
            return args.length >= 1 && parseColor(args[0]) != null;
        }
        if (name.equals("gradient")) {
            return gradientStops(args).size() >= 1;
        }
        return name.equals("rainbow");
    }

    // Flushing text into the tree
    private static void flush(Node current, StringBuilder text) {
        if (text.length() > 0) {
            current.children.add(new Node(current, text.toString()));
            text.setLength(0);
        }
    }

    // Span rendering
    private static void render(Node node, int color, int flags, Colorizer colorizer, List<Span> out) {
        render(node, color, flags, colorizer, new Counter(), out);
    }

    private static void render(Node node, int color, int flags, Colorizer colorizer, Counter counter,
            List<Span> out) {
        for (Node child : node.children) {
            if (child.text != null) {
                if (colorizer == null) {
                    out.add(new Span(child.text, color, flags));
                    continue;
                }
                child.text.codePoints().forEach(cp -> {
                    String one = new String(Character.toChars(cp));
                    int rgb = Character.isWhitespace(cp) ? colorizer.at(counter.index) : colorizer.at(counter.index++);
                    out.add(new Span(one, rgb, flags));
                });
                continue;
            }
            String name = child.name;
            Integer decoration = DECORATIONS.get(strip(name));
            if (decoration != null) {
                int next = name.startsWith("!") ? flags & ~decoration : flags | decoration;
                render(child, color, next, colorizer, counter, out);
                continue;
            }
            Integer explicit = name.startsWith("#") ? parseColor(name)
                    : NAMED.containsKey(name) ? NAMED.get(name)
                    : name.equals("color") || name.equals("colour") || name.equals("c") ? parseColor(child.args[0])
                    : null;
            if (explicit != null) {
                render(child, explicit, flags, null, out);
                continue;
            }
            int visible = visibleCount(child);
            if (name.equals("gradient")) {
                List<Integer> stops = gradientStops(child.args);
                float phase = phaseOf(child.args);
                render(child, color, flags, i -> gradientAt(stops, visible, i, phase), new Counter(), out);
            } else if (name.equals("rainbow")) {
                float phase = child.args.length >= 1 ? parseFloat(child.args[0].replace("!", "")) : 0f;
                boolean reverse = child.args.length >= 1 && child.args[0].startsWith("!");
                render(child, color, flags, i -> rainbowAt(visible, reverse ? visible - 1 - i : i, phase),
                        new Counter(), out);
            }
        }
    }

    // Visible character count
    private static int visibleCount(Node node) {
        int count = 0;
        for (Node child : node.children) {
            if (child.text != null) {
                count += (int) child.text.codePoints().filter(cp -> !Character.isWhitespace(cp)).count();
            } else {
                count += visibleCount(child);
            }
        }
        return count;
    }

    private static List<Integer> gradientStops(String[] args) {
        List<Integer> stops = new ArrayList<>();
        for (String arg : args) {
            Integer rgb = parseColor(arg);
            if (rgb != null) {
                stops.add(rgb);
            }
        }
        if (stops.size() == 1) {
            stops.add(stops.get(0));
        }
        if (stops.isEmpty()) {
            stops.add(0xFFFFFF);
            stops.add(0x000000);
        }
        return stops;
    }

    private static float phaseOf(String[] args) {
        if (args.length == 0) {
            return 0f;
        }
        String last = args[args.length - 1];
        return parseColor(last) == null ? parseFloat(last) : 0f;
    }

    private static int gradientAt(List<Integer> stops, int count, int index, float phase) {
        float t = count <= 1 ? 0f : index / (float) (count - 1);
        if (phase != 0f) {
            t = ((t + phase) % 1f + 1f) % 1f;
        }
        float scaled = t * (stops.size() - 1);
        int seg = Math.min(stops.size() - 2, (int) Math.floor(scaled));
        float local = scaled - seg;
        return lerp(stops.get(seg), stops.get(seg + 1), local);
    }

    private static int rainbowAt(int count, int index, float phase) {
        float hue = count <= 0 ? 0f : index / (float) count;
        hue = ((hue + phase) % 1f + 1f) % 1f;
        return hsv(hue);
    }

    // Color math
    private static int hsv(float hue) {
        float h = hue * 6f;
        int sector = (int) Math.floor(h) % 6;
        float f = h - (float) Math.floor(h);
        int up = Math.round(f * 255);
        int down = 255 - up;
        return switch (sector) {
            case 0 -> 0xFF0000 | (up << 8);
            case 1 -> (down << 16) | 0x00FF00;
            case 2 -> 0x00FF00 | up;
            case 3 -> (down << 8) | 0x0000FF;
            case 4 -> (up << 16) | 0x0000FF;
            default -> 0xFF0000 | down;
        };
    }

    private static int lerp(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    // Parsing values
    private static Integer parseColor(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().toLowerCase(Locale.ROOT);
        Integer named = NAMED.get(value);
        if (named != null) {
            return named;
        }
        if (!value.startsWith("#") || (value.length() != 4 && value.length() != 7)) {
            return null;
        }
        Integer argb = ColorUtil.parseHex(value);
        return argb == null ? null : argb & 0xFFFFFF;
    }

    private static float parseFloat(String raw) {
        try {
            return Float.parseFloat(raw.trim());
        } catch (NumberFormatException e) {
            return 0f;
        }
    }

    // Merging equal runs
    private static List<Span> merge(List<Span> spans) {
        List<Span> out = new ArrayList<>(spans.size());
        for (Span span : spans) {
            if (span.text().isEmpty()) {
                continue;
            }
            if (!out.isEmpty()) {
                Span last = out.get(out.size() - 1);
                if (last.rgb() == span.rgb() && last.flags() == span.flags()) {
                    out.set(out.size() - 1, new Span(last.text() + span.text(), last.rgb(), last.flags()));
                    continue;
                }
            }
            out.add(span);
        }
        return out;
    }
}
