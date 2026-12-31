package io.github.luanfrombrazil.kvasir.note;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The file of a note against what the user edits. What comes before the user's text is the
 * track's preamble and the card's title, added on saving, so the file on disk is always a
 * complete document. A title, author or date written in the note takes priority over them.
 */
public final class NoteDocument {

    public static final String EMPTY_SOURCE = "\\begin{document}\n\\maketitle\n\n\n\\end{document}";

    private static final String BEGIN = "\\begin{document}";
    private static final String END = "\\end{document}";
    /** The last line of the header the app writes: the note the user edits comes after it. */
    private static final String SOURCE_MARK = "% note\n";
    /** Where the header the app writes starts its own part, after the trilha's preamble. */
    private static final String HEADER = NoteLinks.FALLBACK_DEFINITION + "\n\n\\title{";
    private static final Pattern OVERRIDE = Pattern.compile("(?m)^(?:[^%\\n]*?)(\\\\(?:title|author|date)\\{)");

    private static final Pattern CITE =
            Pattern.compile("\\\\(?:no)?cite[a-zA-Z]*\\*?\\s*(?:\\[[^\\]]*]\\s*)*\\{([^}]*)}");
    private static final Pattern OWN_BIBLIOGRAPHY =
            Pattern.compile("\\\\bibliography\\{|\\\\printbibliography|\\{thebibliography}|\\{biblatex}");

    /** The name of the .bib the app puts beside a note that cites; a copy of the track's. */
    public static final String BIBLIOGRAPHY = "bibliografia";

    private NoteDocument() {
    }

    /** The keys cited in the text, in order. */
    public static Set<String> cited(String source) {
        Set<String> keys = new LinkedHashSet<>();
        Matcher matcher = CITE.matcher(source);
        while (matcher.find()) {
            for (String key : matcher.group(1).split(",")) {
                if (!key.isBlank() && !key.strip().equals("*")) {
                    keys.add(key.strip());
                }
            }
        }
        return keys;
    }

    /** A note that cites ends with its list of references, unless it or the preamble makes one. */
    private static String references(String preamble, String source) {
        if (cited(source).isEmpty() || OWN_BIBLIOGRAPHY.matcher(preamble + source).find()) {
            return "";
        }
        // abntex2cite chooses the style by itself; natbib needs one of its own.
        String style = preamble.contains("abntex2cite") ? "" : preamble.contains("natbib") ? "plainnat" : "plain";
        return "\\AtEndDocument{\\IfFileExists{" + BIBLIOGRAPHY + ".bib}{"
                + (style.isEmpty() ? "" : "\\bibliographystyle{" + style + "}") + "\\bibliography{" + BIBLIOGRAPHY + "}}{}}\n";
    }

    /** The author of every note, from Configurações › Geral; a note that writes its own \author wins. */
    private static volatile String author = "";

    public static String author() {
        return author;
    }

    public static void setAuthor(String name) {
        author = name == null ? "" : name.strip();
    }

    public static String compose(String preamble, String title, String source) {
        return header(preamble, title, source) + source + "\n";
    }

    /** What the user edits. A text with no \begin{document} is placed inside an empty document. */
    public static String source(String file) {
        int start = bodyStart(file);
        if (start < 0) {
            return file.isBlank() ? EMPTY_SOURCE : BEGIN + "\n" + file.strip() + "\n" + END;
        }
        return file.substring(start).strip();
    }

    /**
     * Where the note the user edits starts in the file: after the header the app wrote, or at its
     * \begin{document} when another program wrote it; -1 when it has neither. Only the mark that ends
     * the app's header counts: a line "% note" in the trilha's preamble, or in a file written
     * elsewhere, is a comment like any other.
     */
    private static int bodyStart(String file) {
        int header = file.indexOf(HEADER);
        int mark = header < 0 ? -1 : file.indexOf("\n" + SOURCE_MARK, header);
        return mark >= 0 ? mark + 1 + SOURCE_MARK.length() : file.indexOf(BEGIN);
    }

    /** How many lines of the file come before the first line the user sees. */
    public static int headerLines(String preamble, String title, String source) {
        return (int) header(preamble, title, source).chars().filter(c -> c == '\n').count();
    }

    /** The same for a whole file, such as the one a PDF was compiled from. */
    public static int headerLines(String file) {
        return (int) file.substring(0, Math.max(0, bodyStart(file))).chars().filter(c -> c == '\n').count();
    }

    private static String header(String preamble, String title, String source) {
        String start = preamble.endsWith("\n") ? preamble : preamble + "\n";
        // A figure needs graphicx: added here when neither the preamble nor the note loads it.
        if (source.contains("\\includegraphics") && !TexEdits.loadsGraphicx(preamble) && !TexEdits.loadsGraphicx(source)) {
            start += "\\usepackage{graphicx}\n";
        }
        return start + references(preamble, source) + NoteLinks.FALLBACK_DEFINITION + "\n\n\\title{" + titleInTex(title) + "}\n\\author{" + titleInTex(author) + "}\n"
                + overrides(source) + "\n" + SOURCE_MARK;
    }

    /** A title may hold LaTeX, such as $x^2$, but a loose % or & in it would break the note. */
    static String titleInTex(String title) {
        String tex = title.replaceAll("(?<!\\\\)([%&#])", "\\\\$1");
        long dollars = tex.replace("\\$", "").chars().filter(c -> c == '$').count();
        if (dollars > 0 && dollars % 2 == 0 || tex.contains("\\(")) {
            return tex;
        }
        return tex.replaceAll("(?<!\\\\)\\$", "\\\\\\$").replaceAll("(?<!\\\\)_", "\\\\_")
                .replaceAll("(?<!\\\\)\\^", "\\\\^{}");
    }

    /** Copies the note's own commands to the header, so they count wherever they were written. */
    static String overrides(String source) {
        StringBuilder found = new StringBuilder();
        Matcher matcher = OVERRIDE.matcher(source);
        while (matcher.find()) {
            int end = closingBrace(source, matcher.end());
            if (end > 0) {
                found.append(source, matcher.start(1), end + 1).append('\n');
            }
        }
        return found.toString();
    }

    static int closingBrace(String text, int from) {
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
}
