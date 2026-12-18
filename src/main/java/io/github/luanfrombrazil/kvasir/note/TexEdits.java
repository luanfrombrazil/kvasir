package io.github.luanfrombrazil.kvasir.note;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The edits of the note's toolbar, worked out on the text alone: what to replace and where the
 * cursor or the selection ends up. The editor only applies them.
 */
public final class TexEdits {

    /** Replace [start, end) with the text, then select [selectStart, selectEnd) of the new text. */
    public record Edit(int start, int end, String text, int selectStart, int selectEnd) {
    }

    /** The headings of the menu, each with the command it writes; plain text writes none. */
    public enum Heading {
        TEXT("Texto normal", null),
        SECTION("Section", "section"),
        SUBSECTION("Subsection", "subsection"),
        SUBSUBSECTION("Subsubsection", "subsubsection"),
        PARAGRAPH("Paragraph", "paragraph"),
        SUBPARAGRAPH("Subparagraph", "subparagraph");

        private final String label;
        private final String command;

        Heading(String label, String command) {
            this.label = label;
            this.command = command;
        }

        public String label() {
            return label;
        }

        public String command() {
            return command;
        }
    }

    private static final Pattern HEADING = Pattern.compile(
            "^\\\\(?:(?:sub){0,2}section|(?:sub)?paragraph)\\*?\\{(.*)}\\s*$");
    private static final Pattern GRAPHICX = Pattern.compile(
            "(?m)^[^%\\n]*\\\\usepackage\\s*(?:\\[[^]]*])?\\s*\\{[^}]*\\bgraphicx\\b[^}]*}");

    /**
     * Where a line of one version of a text is in another: the closest line that says the same, or
     * the same place when it was rewritten.
     */
    static int sameLine(java.util.List<String> from, int line, java.util.List<String> to) {
        int place = Math.clamp(line, 0, Math.max(0, to.size() - 1));
        if (line < 0 || line >= from.size()) {
            return place;
        }
        String text = from.get(line).strip();
        for (int away = 0; !text.isEmpty() && away < to.size(); away++) {
            for (int at : new int[]{line + away, line - away}) {
                if (at >= 0 && at < to.size() && to.get(at).strip().equals(text)) {
                    return at;
                }
            }
        }
        return place;
    }

    private TexEdits() {
    }

    /**
     * Wraps the selection; with nothing selected, the cursor lands between the two parts. The
     * wrapped text stays selected, inside the braces.
     */
    public static Edit wrap(String text, int start, int end, String before, String after) {
        String selected = text.substring(start, end);
        int inside = start + before.length();
        return new Edit(start, end, before + selected + after, inside, inside + selected.length());
    }

    /**
     * Turns the selection, or the line of the cursor, into that heading; a line that already is a
     * heading changes level. The cursor ends inside the braces, after the title.
     */
    public static Edit heading(String text, int start, int end, Heading heading) {
        boolean oneLine = end > start && text.substring(start, end).indexOf('\n') < 0;
        int lineStart = text.lastIndexOf('\n', Math.max(0, start - 1)) + 1;
        if (start == 0) {
            lineStart = 0;
        }
        int lineEnd = text.indexOf('\n', start);
        if (lineEnd < 0) {
            lineEnd = text.length();
        }
        String line = text.substring(lineStart, lineEnd);
        String content = line.strip();
        boolean wholeLine = oneLine && text.substring(start, end).strip().equals(content);
        if (oneLine && !wholeLine) {
            if (heading.command() == null) {
                return new Edit(start, end, text.substring(start, end), start, end);
            }
            return wrap(text, start, end, "\\" + heading.command() + "{", "}");
        }
        String indent = line.substring(0, line.length() - line.stripLeading().length());
        Matcher matcher = HEADING.matcher(content);
        String title = matcher.matches() ? matcher.group(1) : content;
        String written = heading.command() == null ? title : "\\" + heading.command() + "{" + title + "}";
        int caret = lineStart + indent.length() + (heading.command() == null ? title.length()
                : heading.command().length() + 2 + title.length());
        return new Edit(lineStart, lineEnd, indent + written, caret, caret);
    }

    /**
     * A figure on lines of its own at the cursor, with the picture, an empty caption where the
     * cursor goes, and a label from the picture's name.
     */
    public static Edit figure(String text, int caret, String file, String label) {
        int lineStart = caret == 0 ? 0 : text.lastIndexOf('\n', caret - 1) + 1;
        boolean atLineStart = text.substring(lineStart, caret).isBlank();
        int at = atLineStart ? lineStart : caret;
        String lead = atLineStart ? "" : "\n";
        String head = lead + "\\begin{figure}[h]\n  \\centering\n  \\includegraphics[width=0.8\\linewidth]{" + file
                + "}\n  \\caption{";
        String tail = "}\n  \\label{fig:" + label + "}\n\\end{figure}\n";
        int inCaption = at + head.length();
        return new Edit(at, caret, head + tail, inCaption, inCaption);
    }

    /** An edit with the places Tab goes to after it, in order. */
    public record WithFields(Edit edit, List<Integer> fields) {
    }

    /** The extensions of the pictures dropped in the editor. */
    public static final Set<String> PICTURES = Set.of("png", "jpg", "jpeg", "gif", "pdf", "svg");

    public static boolean picture(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 && PICTURES.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    /**
     * The pictures dropped at a place: one figure each, on lines of their own (under the line when
     * dropped in its middle), at the indent of the place. The cursor goes to the first caption; Tab
     * goes to its label, then to the caption and label of the next.
     *
     * @param pictures the file of each picture as \includegraphics reads it, and its label
     */
    public static WithFields figures(String text, int caret, List<String[]> pictures) {
        int lineStart = TexEnter.lineStart(text, caret);
        int lineEnd = TexEnter.lineEnd(text, caret);
        String line = text.substring(lineStart, lineEnd);
        String indent = TexEnter.indentOf(line);
        int at;
        int end;
        String lead = "";
        String tail = "";
        if (line.isBlank()) {
            at = lineStart;
            end = lineEnd;
            indent = line;
        } else if (text.substring(lineStart, caret).isBlank()) {
            at = lineStart;
            end = lineStart;
            tail = "\n";
        } else {
            at = lineEnd;
            end = lineEnd;
            lead = "\n";
            if (TexEnter.opensEnvironment(line)) {
                indent += TexEnter.LEVEL;
            }
        }
        StringBuilder snippet = new StringBuilder(lead);
        for (int i = 0; i < pictures.size(); i++) {
            String inner = indent + TexEnter.LEVEL;
            snippet.append(i > 0 ? "\n" : "").append(indent).append("\\begin{figure}[h]\n")
                    .append(inner).append("\\centering\n")
                    .append(inner).append("\\includegraphics[width=0.8\\linewidth]{").append(pictures.get(i)[0]).append("}\n")
                    .append(inner).append("\\caption{\u0000}\n")
                    .append(inner).append("\\label{fig:").append(pictures.get(i)[1]).append("\u0000}\n")
                    .append(indent).append("\\end{figure}");
        }
        snippet.append(tail);
        StringBuilder written = new StringBuilder();
        List<Integer> fields = new java.util.ArrayList<>();
        for (int i = 0; i < snippet.length(); i++) {
            if (snippet.charAt(i) == '\u0000') {
                fields.add(at + written.length());
            } else {
                written.append(snippet.charAt(i));
            }
        }
        int first = fields.removeFirst();
        return new WithFields(new Edit(at, end, written.toString(), first, first), fields);
    }

    /** \cite with the key, in place of the selection, the cursor after it. */
    public static Edit cite(String text, int start, int end, String key) {
        String written = "\\cite{" + key + "}";
        return new Edit(start, end, written, start + written.length(), start + written.length());
    }

    /** Whether the text loads graphicx, alone or with other packages, outside a comment. */
    public static boolean loadsGraphicx(String text) {
        return text != null && GRAPHICX.matcher(text).find();
    }

    /**
     * A name for a picture copied into the card's folder: plain letters, digits and hyphens, so
     * \includegraphics reads it anywhere; a number is added when the name is taken.
     */
    public static String imageName(String original, Set<String> taken) {
        int dot = original.lastIndexOf('.');
        String stem = dot > 0 ? original.substring(0, dot) : original;
        String extension = dot > 0 ? original.substring(dot + 1).toLowerCase(Locale.ROOT) : "png";
        String slug = Normalizer.normalize(stem, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (slug.isEmpty()) {
            slug = "figura";
        }
        String name = slug + "." + extension;
        for (int n = 2; taken.contains(name); n++) {
            name = slug + "-" + n + "." + extension;
        }
        return name;
    }
}
