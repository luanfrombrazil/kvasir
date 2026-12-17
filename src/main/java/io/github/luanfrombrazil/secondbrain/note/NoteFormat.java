package io.github.luanfrombrazil.secondbrain.note;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The two kinds of note a card can have: LaTeX, compiled to a PDF, and Markdown, shown as HTML
 * on the paper without compiling. The default for new cards is chosen in Configurações › Geral.
 */
public enum NoteFormat {
    TEX(".tex"),
    MD(".md");

    private final String extension;

    NoteFormat(String extension) {
        this.extension = extension;
    }

    /** With the dot, as ".md". */
    public String extension() {
        return extension;
    }

    /** "md" or "tex", as written in the settings. */
    public String id() {
        return extension.substring(1);
    }

    /** The format of a note's file, by its extension; anything but .md is LaTeX. */
    public static NoteFormat of(String fileName) {
        return fileName.toLowerCase(Locale.ROOT).endsWith(MD.extension) ? MD : TEX;
    }

    public static NoteFormat of(Path file) {
        return of(file.getFileName().toString());
    }

    /** "md" or "tex"; anything else is LaTeX. */
    public static NoteFormat byId(String id) {
        return "md".equals(id) ? MD : TEX;
    }

    /** Whether the file is a note of either kind. */
    public static boolean isNote(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        return lower.endsWith(TEX.extension) || lower.endsWith(MD.extension);
    }

    /** The path or name without its .tex or .md. */
    public static String stem(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        for (NoteFormat format : values()) {
            if (lower.endsWith(format.extension)) {
                return path.substring(0, path.length() - format.extension.length());
            }
        }
        return path;
    }

    /** Every file name a note with this stem could have, so a new note never takes one in use. */
    public static List<String> names(String stem) {
        return List.of(stem + TEX.extension, stem + MD.extension);
    }

    private static volatile NoteFormat preferred = TEX;

    /** The format of the notes of new cards (Configurações › Geral). */
    public static NoteFormat preferred() {
        return preferred;
    }

    public static void setPreferred(NoteFormat format) {
        preferred = format == null ? TEX : format;
    }

    /** What the user edits: a .tex without the header the app writes; a .md as it is. */
    public String source(String file) {
        return this == MD ? file : NoteDocument.source(file);
    }

    /** The headings of the note, which suggest ghost cards (D-57). */
    public List<String> headings(String file) {
        return this == MD ? MarkdownText.headings(file) : NoteSections.titles(NoteDocument.source(file));
    }

    /** The other notes this one points to: \nota{…} in a .tex, [[…]] in a .md (D-50). */
    public Set<String> links(String file) {
        return this == MD ? MarkdownText.links(file) : NoteLinks.names(file);
    }

    /** The bibliography keys the note cites: \cite{…} in a .tex, [@…] in a .md. */
    public Set<String> cited(String file) {
        return this == MD ? MarkdownText.cited(file) : NoteDocument.cited(file);
    }

    /** The text a new note starts with; a .md starts empty, since the paper shows the title above it. */
    public String template(String preamble, String title) {
        return this == MD ? "" : NoteDocument.compose(preamble, title, NoteDocument.EMPTY_SOURCE);
    }
}
