package io.github.luanfrombrazil.kvasir.bibliography;

import io.github.luanfrombrazil.kvasir.text.Fold;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The .bib of a track (D-56). The app only adds entries that are missing, so what the user edits in
 * the file stays. The field "library" of an entry says which work of the Biblioteca it is.
 */
public final class BibFile {

    /** One entry as written in the file. */
    public record Entry(String key, String body) {

        /** A field without its braces or quotes, or null. */
        public String field(String name) {
            Matcher matcher = Pattern.compile("(?i)(?:^|[,\\s])" + Pattern.quote(name) + "\\s*=\\s*").matcher(body);
            if (!matcher.find()) {
                return null;
            }
            int at = matcher.end();
            if (at < body.length() && body.charAt(at) == '{') {
                int end = closing(body, at);
                return end < 0 ? null : body.substring(at + 1, end).replaceAll("^\\{(.*)}$", "$1");
            }
            Matcher plain = Pattern.compile("\"([^\"]*)\"|[^,\\s}]+").matcher(body);
            return plain.find(at) ? plain.group(1) != null ? plain.group(1) : plain.group() : null;
        }
    }

    private static final Pattern START = Pattern.compile("@(\\w+)\\s*\\{\\s*([^,\\s}]+)\\s*,");

    private final StringBuilder text;
    private final List<Entry> entries = new ArrayList<>();
    private boolean changed;

    public BibFile(String text) {
        this.text = new StringBuilder(text);
        Matcher matcher = START.matcher(text);
        int from = 0;
        while (matcher.find(from)) {
            int end = closing(text, text.indexOf('{', matcher.start()));
            if (end < 0) {
                break;
            }
            entries.add(new Entry(matcher.group(2), text.substring(Math.min(matcher.end(), end), end)));
            from = end;
        }
    }

    public static BibFile read(Path file) throws IOException {
        return new BibFile(Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : "");
    }

    /** Writes the file only when an entry was added. */
    public void save(Path file) throws IOException {
        if (changed) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text, StandardCharsets.UTF_8);
            changed = false;
        }
    }

    public Optional<Entry> entry(String key) {
        return entries.stream().filter(e -> e.key().equals(key)).findFirst();
    }

    /** The key the work already has in this file. */
    public Optional<String> keyOf(Reference work) {
        return entries.stream().filter(e -> work.id().equals(e.field("library"))).map(Entry::key).findFirst();
    }

    public void add(String key, Reference work) {
        String entry = write(key, work);
        if (!text.isEmpty()) {
            text.append(text.charAt(text.length() - 1) == '\n' ? "\n" : "\n\n");
        }
        text.append(entry).append('\n');
        entries.add(new Entry(key, entry.substring(entry.indexOf(',') + 1, entry.length() - 1)));
        changed = true;
    }

    /**
     * The key of a work by its first author's surname and the year, as in stewart2013.
     * "James Stewart", "Stewart, James" and "Vaswani et al." give stewart, stewart and vaswani.
     */
    public static String citeKey(String authors, String year) {
        String surname = authors == null ? "anon" : surname(authors);
        String key = Fold.plain(surname + (year == null ? "" : year)).replaceAll("[^a-z0-9]", "");
        return key.isEmpty() ? "item" : key;
    }

    private static String surname(String authors) {
        // A name that is only a separator, such as ";" in a PDF's metadata, splits into nothing.
        String[] names = authors.split("(?i)\\s+and\\s+|;|&");
        String first = (names.length == 0 ? "" : names[0]).replaceAll("(?i)\\bet\\s+al\\.?", "").strip();
        if (first.contains(",")) {
            return first.substring(0, first.indexOf(',')).strip();
        }
        String[] words = first.split("\\s+");
        return words[words.length - 1];
    }

    static String write(String key, Reference work) {
        StringBuilder entry = new StringBuilder(work.article() ? "@article{" : "@book{").append(key).append(",\n");
        // The second pair of braces keeps the capital letters of the title.
        field(entry, "title", "{" + escape(work.title()) + "}");
        if (work.author() != null) {
            field(entry, "author", escape(work.author().replaceAll("(?i),?\\s*\\bet\\s+al\\.?", "; others")
                    .replaceAll("\\s*;\\s*", " and ")));
        }
        field(entry, work.article() ? "journal" : "publisher", escape(work.publisher()));
        field(entry, "year", escape(work.year()));
        field(entry, "isbn", work.isbn());
        field(entry, "doi", work.doi());
        field(entry, "library", work.id());
        return entry.append('}').toString();
    }

    private static void field(StringBuilder entry, String name, String value) {
        if (value != null) {
            entry.append("  ").append(name).append(" = {").append(value).append("},\n");
        }
    }

    private static String escape(String text) {
        return text == null ? null : text.replaceAll("[{}\\\\]", "").replaceAll("([&%#$_])", "\\\\$1");
    }

    /** One line of a list of references, in LaTeX. */
    public static String line(Entry entry) {
        StringBuilder line = new StringBuilder();
        String author = entry.field("author");
        if (author != null) {
            line.append(author.replace(" and others", " et al.").replace(" and ", ", ")).append(". ");
        }
        line.append("\\emph{").append(entry.field("title") == null ? entry.key() : entry.field("title")).append("}.");
        String where = entry.field("publisher") != null ? entry.field("publisher") : entry.field("journal");
        String year = entry.field("year");
        if (where != null || year != null) {
            line.append(' ').append(where == null ? year : year == null ? where : where + ", " + year).append('.');
        }
        return line.toString();
    }

    private static int closing(String text, int open) {
        int depth = 0;
        for (int i = open; i >= 0 && i < text.length(); i++) {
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
