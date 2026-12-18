package io.github.luanfrombrazil.kvasir.note;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The headings of a note, which suggest ghost cards: parts worth a note of their own. */
public final class NoteSections {

    private static final Pattern HEADING = Pattern.compile(
            "\\\\(?:part|chapter|section|subsection|subsubsection)\\*?\\{");

    private NoteSections() {
    }

    /** Every heading title, in order, ignoring commented lines. */
    public static List<String> titles(String text) {
        List<String> titles = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String code = withoutComment(line);
            Matcher matcher = HEADING.matcher(code);
            while (matcher.find()) {
                int end = closingBrace(code, matcher.end());
                if (end > matcher.end()) {
                    String title = code.substring(matcher.end(), end).strip();
                    if (!title.isEmpty()) {
                        titles.add(title);
                    }
                }
            }
        }
        return titles;
    }

    private static int closingBrace(String text, int from) {
        int depth = 1;
        for (int i = from; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                i++;
            } else if (c == '{') {
                depth++;
            } else if (c == '}' && --depth == 0) {
                return i;
            }
        }
        return -1;
    }

    private static String withoutComment(String line) {
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == '%' && (i == 0 || line.charAt(i - 1) != '\\')) {
                return line.substring(0, i);
            }
        }
        return line;
    }
}
