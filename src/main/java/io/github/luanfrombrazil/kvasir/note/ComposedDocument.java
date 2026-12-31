package io.github.luanfrombrazil.kvasir.note;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Several notes joined in one .tex, with the preamble of the track (D-55). Each line of a note stays
 * one line of the document, so a point of the PDF leads back to the note it came from.
 */
public final class ComposedDocument {

    /**
     * One note of the document.
     *
     * @param id     what the place in the PDF leads back to
     * @param source the note, from \begin{document} to \end{document}
     * @param note   its file: the pictures are beside it or in the folder with its name
     * @param depth  0, or how deep in the inner graphs it is
     */
    public record Part(String id, String title, String source, Path note, int depth) {
    }

    /**
     * @param documentClass article, report or book, in place of the preamble's; null keeps it
     * @param unified       each note becomes a \chapter (report, book) or a \section (article), its
     *                      own headings go one level down, and the references are one list at the
     *                      end; otherwise the notes go as they are, each with its own list
     */
    public record Options(String documentClass, boolean unified) {

        /** The level a note takes: 0 is \chapter, 1 is \section. */
        int level() {
            return "book".equals(documentClass) || "report".equals(documentClass) ? 0 : 1;
        }
    }

    /** The classes offered, in order. */
    public static final List<String> CLASSES = List.of("article", "report", "book");

    private static final Pattern DOCUMENT_CLASS = Pattern.compile("\\\\documentclass\\s*(\\[[^\\]]*])?\\s*\\{[^}]*}");

    /** A line of a note: 1 is the one with \begin{document}. */
    public record Place(String id, int line) {
    }

    private record Range(String id, int first, int last, int noteLine) {
    }

    private static final String BEGIN = "\\begin{document}";
    private static final String END = "\\end{document}";
    private static final List<String> LEVELS =
            List.of("chapter", "section", "subsection", "subsubsection", "paragraph", "subparagraph");
    private static final Pattern HEADING =
            Pattern.compile("\\\\(chapter|section|subsection|subsubsection|paragraph|subparagraph)(?=\\*?\\s*[\\[{])");
    private static final Pattern LABEL =
            Pattern.compile("\\\\(label|ref|eqref|pageref|autoref|cref|Cref|nameref)\\{([^}]*)}");
    private static final Pattern PICTURE = Pattern.compile("(\\\\includegraphics\\*?\\s*(?:\\[[^\\]]*])?\\s*)\\{([^}]*)}");
    /** What counts once in a document, and so leaves the notes. */
    private static final Pattern ONCE = Pattern.compile(
            "\\\\(?:maketitle|printbibliography)(?![a-zA-Z])|\\\\(?:title|author|date|bibliographystyle|bibliography)\\{");
    private static final Pattern CITED = Pattern.compile("(\\\\(?:no)?cite[a-zA-Z]*\\*?\\s*(?:\\[[^\\]]*]\\s*)*)\\{([^}]*)}");
    private static final List<String> PICTURES = List.of("", ".pdf", ".png", ".jpg", ".jpeg");

    private final String text;
    private final List<Range> ranges = new ArrayList<>();

    /**
     * @param folder     where it will be compiled: the pictures are copied there
     * @param references the list of references of these keys, in LaTeX, each key written as the function
     *                   given says; used when each note has its own list
     */
    public ComposedDocument(String preamble, String title, List<Part> parts, Options options, Path folder,
                            BiFunction<Set<String>, String, String> references) throws IOException {
        if (options.documentClass() != null) {
            preamble = withClass(preamble, options.documentClass());
        }
        StringBuilder body = new StringBuilder(BEGIN + "\n\\maketitle\n");
        List<Range> inBody = new ArrayList<>();
        int number = 0;
        for (Part part : parts) {
            String prefix = "n" + ++number;
            if (options.unified()) {
                // The title leaves the note's first line in the place it has in the note.
                body.append('\\').append(LEVELS.get(Math.min(options.level() + part.depth(), LEVELS.size() - 1)))
                        .append('{').append(NoteDocument.titleInTex(part.title())).append("}\n");
                inBody.add(new Range(part.id(), lines(body), lines(body), 1));
            }
            String note = part.source();
            int begin = note.indexOf(BEGIN);
            int end = note.lastIndexOf(END);
            int from = begin < 0 ? 0 : begin + BEGIN.length();
            String own = note.substring(from, end < from ? note.length() : end);
            int firstLine = lines(note.substring(0, from)) + 1;
            Set<String> cited = NoteDocument.cited(own);
            own = withoutOnce(own);
            own = shift(own, options.unified() ? options.level() + part.depth() : 0);
            own = LABEL.matcher(own).replaceAll(m -> Matcher.quoteReplacement(
                    "\\" + m.group(1) + "{" + m.group(2).replaceAll("(^|,)\\s*", "$1" + prefix + ":") + "}"));
            own = pictures(own, part.note(), folder, prefix);
            String list = "";
            if (!options.unified() && !cited.isEmpty()) {
                own = CITED.matcher(own).replaceAll(m -> Matcher.quoteReplacement(
                        m.group(1) + "{" + m.group(2).replaceAll("(^|,)\\s*", "$1" + prefix + ":") + "}"));
                list = references.apply(cited, prefix + ":");
            }
            int first = lines(body) + 1;
            body.append(own).append('\n');
            inBody.add(new Range(part.id(), first, lines(body), firstLine));
            body.append(list);
        }
        body.append(END);
        text = NoteDocument.compose(preamble, title, body.toString());
        int header = NoteDocument.headerLines(preamble, title, body.toString());
        inBody.forEach(r -> ranges.add(new Range(r.id(), r.first() + header, r.last() + header, r.noteLine())));
    }

    /** The preamble with this class, its options kept; the class goes first when it has none. */
    public static String withClass(String preamble, String documentClass) {
        Matcher matcher = DOCUMENT_CLASS.matcher(preamble);
        if (!matcher.find()) {
            return "\\documentclass{" + documentClass + "}\n" + preamble;
        }
        String options = matcher.group(1) == null ? "" : matcher.group(1);
        return preamble.substring(0, matcher.start()) + "\\documentclass" + options + "{" + documentClass + "}"
                + preamble.substring(matcher.end());
    }

    /** The class of the preamble, or article when it names none of the ones offered. */
    public static String documentClass(String preamble) {
        Matcher matcher = DOCUMENT_CLASS.matcher(preamble);
        if (matcher.find()) {
            String name = matcher.group().replaceAll(".*\\{([^}]*)}$", "$1").strip();
            if (CLASSES.contains(name)) {
                return name;
            }
        }
        return "article";
    }

    /** The whole .tex. */
    public String text() {
        return text;
    }

    /** The line of the note a line of the document came from, or null when it is of none. */
    public Place place(int line) {
        return ranges.stream().filter(r -> line >= r.first() && line <= r.last()).findFirst()
                .map(r -> new Place(r.id(), r.noteLine() + line - r.first())).orElse(null);
    }

    private static int lines(CharSequence text) {
        return (int) text.chars().filter(c -> c == '\n').count();
    }

    /** The lines stay as many as they were. */
    private static String withoutOnce(String text) {
        StringBuilder out = new StringBuilder();
        Matcher matcher = ONCE.matcher(text);
        int from = 0;
        while (matcher.find(from)) {
            int end = matcher.group().endsWith("{") ? NoteDocument.closingBrace(text, matcher.end()) + 1 : matcher.end();
            if (end == 0) {
                break;
            }
            out.append(text, from, matcher.start()).append("\n".repeat(lines(text.substring(matcher.start(), end))));
            from = end;
        }
        return out.append(text.substring(from)).toString();
    }

    private static String shift(String text, int by) {
        return by == 0 ? text : HEADING.matcher(text).replaceAll(m -> Matcher.quoteReplacement(
                "\\" + LEVELS.get(Math.min(LEVELS.indexOf(m.group(1)) + by, LEVELS.size() - 1))));
    }

    /** Two notes may have pictures with the same name, so each note's go to a folder of its own. */
    private static String pictures(String text, Path note, Path folder, String prefix) throws IOException {
        Matcher matcher = PICTURE.matcher(text);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            Path found = picture(note, matcher.group(2).strip());
            String name = matcher.group(2);
            if (found != null) {
                String file = found.getFileName().toString();
                int dot = file.lastIndexOf('.');
                // TeX does not take every name: the copy has a plain one.
                name = prefix + "-" + Integer.toHexString(found.toString().hashCode()) + (dot < 0 ? "" : file.substring(dot));
                Files.copy(found, folder.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(matcher.group(1) + "{" + name + "}"));
        }
        return matcher.appendTail(out).toString();
    }

    private static Path picture(Path note, String name) {
        Path beside = note.toAbsolutePath().getParent();
        Path own = beside.resolve(note.getFileName().toString().replaceFirst("\\.tex$", ""));
        for (Path place : List.of(beside, own)) {
            for (String ending : PICTURES) {
                try {
                    Path file = place.resolve(name + ending);
                    if (Files.isRegularFile(file)) {
                        return file;
                    }
                } catch (java.nio.file.InvalidPathException notAName) {
                    return null;
                }
            }
        }
        return null;
    }
}
