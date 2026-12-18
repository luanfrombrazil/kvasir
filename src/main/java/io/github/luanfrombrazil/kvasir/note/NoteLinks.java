package io.github.luanfrombrazil.kvasir.note;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The automatic links of a note: each \nota{name}{text} in its text points to another note.
 * They are read from the text and never stored, so deleting the command deletes the link (D-50).
 */
public final class NoteLinks {

    /** Defines the command when the track's preamble does not, so the note compiles anywhere. */
    public static final String FALLBACK_DEFINITION = "\\providecommand{\\nota}[2]{#2}";

    private static final Pattern COMMAND = Pattern.compile("\\\\nota\\{([^}]*)\\}");

    /** A note that can be linked: the name to write and the title to show. */
    public record Target(String name, String title) {
    }

    private NoteLinks() {
    }

    /** The names linked by the text, ignoring commented lines. */
    public static Set<String> names(String text) {
        Set<String> names = new LinkedHashSet<>();
        for (String line : text.split("\\R")) {
            String code = withoutComment(line);
            Matcher matcher = COMMAND.matcher(code);
            while (matcher.find()) {
                names.add(matcher.group(1).strip());
            }
        }
        return names;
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
