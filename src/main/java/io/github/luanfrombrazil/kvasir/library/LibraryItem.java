package io.github.luanfrombrazil.kvasir.library;

import java.nio.file.Path;

/**
 * One document of the Biblioteca (D-85): a book, slides or an article, read from its file.
 *
 * @param file      where it is, inside the Biblioteca folder
 * @param title     from the file's own data, or its name when it has none
 * @param author    null when unknown
 * @param publisher null when unknown
 * @param year      null when unknown
 * @param pages     0 when unknown; in an EPUB, which has no pages, an estimate from the length of its text
 * @param summary   the description of an article, or null
 * @param doi       null when the file does not say
 * @param language  the code the file gives ("pt-BR", "en"), or null
 * @param added     when the file came into the Biblioteca, in milliseconds, or 0 when unknown
 */
public record LibraryItem(Path file, Kind kind, Format format, String title, String author, String publisher,
                          String year, int pages, String summary, String doi, String language, long added) {

    public LibraryItem(Path file, Kind kind, Format format, String title, String author, String publisher,
                       String year, int pages, String summary, String doi) {
        this(file, kind, format, title, author, publisher, year, pages, summary, doi, null, 0);
    }

    public LibraryItem withAdded(long when) {
        return new LibraryItem(file, kind, format, title, author, publisher, year, pages, summary, doi, language, when);
    }

    public enum Kind {
        BOOK("Livros"), SLIDES("Slides"), ARTICLE("Artigos");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public enum Format {
        /** DjVu: on the shelf like the others, but opened in the program of the system. */
        PDF, EPUB, DJVU;

        public static Format of(Path file) {
            String name = file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
            if (name.endsWith(".pdf")) {
                return PDF;
            }
            if (name.endsWith(".djvu") || name.endsWith(".djv")) {
                return DJVU;
            }
            return name.endsWith(".epub") ? EPUB : null;
        }

        /** Whether the app's reader opens it. */
        public boolean readHere() {
            return this != DJVU;
        }
    }

    /** A stable key for the reading position and the links: the path inside the Biblioteca, with / */
    public String key(Path library) {
        return library.relativize(file).toString().replace('\\', '/');
    }
}
