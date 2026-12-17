package io.github.luanfrombrazil.secondbrain.note;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the app reads from the text of a .md note: its headings (the ghost cards, D-57), its
 * references to other notes, [[name]] or [[name|text]] (D-50), and the keys it cites, [@key].
 * Nothing inside code, fenced or inline, counts.
 */
public final class MarkdownText {

    private static final Pattern HEADING = Pattern.compile("^ {0,3}(#{1,6})[ \\t]+(.+?)[ \\t]*#*[ \\t]*$");
    private static final Pattern FENCE = Pattern.compile("^ {0,3}(`{3,}|~{3,})");
    private static final Pattern LINK = Pattern.compile("\\[\\[([^\\]|\\n]+)(?:\\|([^\\]\\n]*))?]]");
    private static final Pattern CITATION = Pattern.compile("\\[(-?@[^\\]\\n]+)]");
    private static final Pattern KEY = Pattern.compile("-?@([\\p{L}\\p{N}_][\\p{L}\\p{N}_:.#$%&+?<>~/-]*)");
    private static final Pattern INLINE_CODE = Pattern.compile("(`+)(?:(?!\\1).)+?\\1");

    private MarkdownText() {
    }

    /** Every heading title, in order. */
    public static List<String> headings(String text) {
        List<String> titles = new ArrayList<>();
        for (String line : prose(text)) {
            Matcher matcher = HEADING.matcher(line);
            if (matcher.matches()) {
                String title = matcher.group(2).strip();
                if (!title.isEmpty()) {
                    titles.add(title);
                }
            }
        }
        return titles;
    }

    /** The names linked by [[name]] and [[name|text]], in order. */
    public static Set<String> links(String text) {
        Set<String> names = new LinkedHashSet<>();
        for (String line : prose(text)) {
            Matcher matcher = LINK.matcher(line);
            while (matcher.find()) {
                String name = matcher.group(1).strip();
                if (!name.isEmpty()) {
                    names.add(name);
                }
            }
        }
        return names;
    }

    /** The keys cited by [@key] and [@a; @b, p. 3], in order. */
    public static Set<String> cited(String text) {
        Set<String> keys = new LinkedHashSet<>();
        for (String line : prose(text)) {
            Matcher matcher = CITATION.matcher(line);
            while (matcher.find()) {
                Matcher key = KEY.matcher(matcher.group(1));
                while (key.find()) {
                    keys.add(key.group(1).replaceAll("[.,;:]+$", ""));
                }
            }
        }
        return keys;
    }

    /**
     * The lines that are not code, each with its inline code blanked out, so a reference written
     * as an example is not read as one. Lines inside a fence come back empty: the count stays.
     */
    static List<String> prose(String text) {
        List<String> lines = new ArrayList<>();
        String fence = null;
        for (String line : text.split("\\R", -1)) {
            Matcher open = FENCE.matcher(line);
            if (fence == null && open.find()) {
                fence = open.group(1);
                lines.add("");
            } else if (fence != null) {
                if (closes(line, fence)) {
                    fence = null;
                }
                lines.add("");
            } else {
                lines.add(blankCode(line));
            }
        }
        return lines;
    }

    private static boolean closes(String line, String fence) {
        String strip = line.strip();
        return strip.length() >= fence.length() && strip.chars().allMatch(c -> c == fence.charAt(0));
    }

    private static String blankCode(String line) {
        Matcher matcher = INLINE_CODE.matcher(line);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(out, " ".repeat(matcher.end() - matcher.start()));
        }
        matcher.appendTail(out);
        return out.toString();
    }
}
