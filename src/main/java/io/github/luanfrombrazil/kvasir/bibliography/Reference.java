package io.github.luanfrombrazil.kvasir.bibliography;

import io.github.luanfrombrazil.kvasir.text.Fold;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A work that can be cited: a file of the Biblioteca, or one found online that has no file.
 *
 * @param id        the path inside the Biblioteca, or what {@link #idOf} gives a work without a file
 * @param author    the authors, separated by "; ", or null
 * @param publisher null when unknown, as the fields after it
 * @param article   an article, not a book
 * @param file      whether the Biblioteca has its file
 */
public record Reference(String id, String title, String author, String publisher, String year, String isbn, String doi,
                        boolean article, boolean file) {

    /** The id of a work without a file: its ISBN or DOI, or its title. It is never the path of a file. */
    public static String idOf(String isbn, String doi, String title) {
        String name = isbn != null ? "isbn-" + isbn : doi != null ? "doi-" + doi : "ref-" + title;
        return Fold.plain(name).replaceAll("[^a-z0-9]+", "-").replaceAll("-$", "");
    }

    /** "James Stewart · Cengage · 2016" */
    public String about() {
        return Stream.of(author, publisher, year).filter(s -> s != null && !s.isBlank()).collect(Collectors.joining(" · "));
    }

    /** Whether every word typed is in the title or among the authors, or it is the ISBN or DOI. */
    public boolean matches(String typed) {
        String query = Fold.plain(typed).strip();
        String digits = digits(query);
        if (isbn != null && digits.length() >= 10 && digits(isbn).equals(digits) || doi != null && query.endsWith(Fold.plain(doi))) {
            return true;
        }
        String text = Fold.plain(title + " " + (author == null ? "" : author));
        return Stream.of(query.split("\\s+")).allMatch(text::contains);
    }

    /** The same work found again, by another way. */
    public boolean sameAs(Reference other) {
        return id.equals(other.id) || isbn != null && other.isbn != null && digits(isbn).equals(digits(other.isbn))
                || doi != null && doi.equalsIgnoreCase(other.doi);
    }

    /** Where the work is on the web, or null. */
    public String url() {
        return doi != null ? "https://doi.org/" + doi : isbn != null ? "https://openlibrary.org/isbn/" + digits(isbn) : null;
    }

    static String digits(String text) {
        return text.replaceAll("[^0-9xX]", "");
    }

    public Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("title", title);
        put(data, "author", author);
        put(data, "publisher", publisher);
        put(data, "year", year);
        put(data, "isbn", isbn);
        put(data, "doi", doi);
        if (article) {
            data.put("article", true);
        }
        return data;
    }

    private static void put(Map<String, Object> data, String key, String value) {
        if (value != null) {
            data.put(key, value);
        }
    }

    public static Reference of(String id, Map<?, ?> data) {
        return new Reference(id, data.get("title") == null ? id : data.get("title").toString(), text(data.get("author")),
                text(data.get("publisher")), text(data.get("year")), text(data.get("isbn")), text(data.get("doi")),
                Boolean.TRUE.equals(data.get("article")), false);
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }
}
