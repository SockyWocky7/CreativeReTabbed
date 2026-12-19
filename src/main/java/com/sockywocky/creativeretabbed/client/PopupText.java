package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PopupText {

    // Line types
    enum Style { HEADING, BULLET, TEXT, GAP }

    record Line(Style style, String text) {}

    // Patterns
    private static final Pattern HEADING = Pattern.compile("^#{1,6}\\s+(.*)$");
    private static final Pattern BULLET = Pattern.compile("^[-*+]\\s+(.*)$");
    private static final Pattern RULE = Pattern.compile("^(?:-{3,}|\\*{3,}|_{3,})$");
    private static final Pattern IMAGE = Pattern.compile("!\\[[^]]*]\\([^)]*\\)");
    private static final Pattern LINK = Pattern.compile("\\[([^]]+)]\\([^)]*\\)");
    private static final Pattern HTML = Pattern.compile("</?[a-zA-Z][^>]*>");
    private static final Pattern ITALIC = Pattern.compile("\\*(\\S(?:[^*]*\\S)?)\\*");

    // Construction
    private PopupText() {}

    // Parsing
    static List<Line> parse(String markdown) {
        List<Line> out = new ArrayList<>();
        if (markdown == null) {
            return out;
        }
        boolean gap = false;
        for (String raw : markdown.split("\\R")) {
            String line = raw.strip();
            Style style = Style.TEXT;
            if (RULE.matcher(line).matches()) {
                line = "";
            }
            Matcher heading = HEADING.matcher(line);
            Matcher bullet = BULLET.matcher(line);
            if (heading.matches()) {
                style = Style.HEADING;
                line = heading.group(1);
            } else if (bullet.matches()) {
                style = Style.BULLET;
                line = bullet.group(1);
            }
            line = plain(line);
            if (line.isEmpty()) {
                gap = true;
                continue;
            }
            if (gap && !out.isEmpty()) {
                out.add(new Line(Style.GAP, ""));
            }
            gap = false;
            out.add(new Line(style, line));
        }
        return out;
    }

    private static String plain(String text) {
        String out = IMAGE.matcher(text).replaceAll("");
        out = LINK.matcher(out).replaceAll("$1");
        out = HTML.matcher(out).replaceAll("");
        out = out.replace("**", "").replace("`", "");
        return ITALIC.matcher(out).replaceAll("$1").strip();
    }
}
