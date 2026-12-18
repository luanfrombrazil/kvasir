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
 * @param pages     0 when unknown (an EPUB has no pages; the reader counts its own)
 * @param summary   the description of an article, or null
 * @param doi       null when the file does not say
 */
public record LibraryItem(Path file, Kind kind, Format format, String title, String author, String publisher,
                          String year, int pages, String summary, String doi) {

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
        PDF, EPUB;

        public static Format of(Path file) {
            String name = file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
            if (name.endsWith(".pdf")) {
                return PDF;
            }
            return name.endsWith(".epub") ? EPUB : null;
        }
    }

    /** A stable key for the reading position and the links: the path inside the Biblioteca, with / */
    public String key(Path library) {
        return library.relativize(file).toString().replace('\\', '/');
    }
}
