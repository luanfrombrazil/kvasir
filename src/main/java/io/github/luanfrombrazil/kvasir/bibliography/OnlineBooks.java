package io.github.luanfrombrazil.kvasir.bibliography;

import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Books from Open Library, and from BrasilAPI when it does not know the ISBN; articles from Crossref, by DOI. */
public final class OnlineBooks implements BookSource {

    private static final Pattern DOI = Pattern.compile("10\\.\\d{4,9}/\\S+");
    private static final int LIMIT = 8;

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Override
    public List<Reference> find(String query) throws IOException {
        Matcher doi = DOI.matcher(query);
        if (doi.find()) {
            String json = get("https://api.crossref.org/works/" + encode(doi.group()));
            return json == null ? List.of() : fromCrossref(json);
        }
        String isbn = isbn(query);
        String fields = "&fields=title,author_name,publisher,first_publish_year,publish_year,isbn&limit=" + LIMIT;
        if (isbn == null) {
            String json = get("https://openlibrary.org/search.json?q=" + encode(query) + fields);
            return json == null ? List.of() : fromOpenLibrary(json, null);
        }
        String json = get("https://openlibrary.org/search.json?isbn=" + isbn + fields);
        List<Reference> found = json == null ? List.of() : fromOpenLibrary(json, isbn);
        if (found.isEmpty() && isbn.length() == 13) {
            json = get("https://brasilapi.com.br/api/isbn/v1/" + isbn);
            found = json == null ? List.of() : fromBrasilApi(json, isbn);
        }
        return found;
    }

    /** The ISBN typed, without hyphens, or null when it is not one. */
    static String isbn(String query) {
        String digits = query.replaceAll("(?i)isbn|[\\s:-]", "");
        return digits.matches("\\d{13}|\\d{9}[\\dxX]") ? digits.toUpperCase(java.util.Locale.ROOT) : null;
    }

    static List<Reference> fromOpenLibrary(String json, String isbn) {
        List<Reference> found = new ArrayList<>();
        for (Map<?, ?> doc : maps(parse(json).get("docs"))) {
            List<String> codes = texts(doc.get("isbn"));
            String code = isbn != null ? isbn : codes.stream().filter(c -> c.length() == 13).findFirst()
                    .orElse(codes.isEmpty() ? null : codes.getFirst());
            Object year = doc.get("first_publish_year") != null ? doc.get("first_publish_year")
                    : texts(doc.get("publish_year")).stream().findFirst().orElse(null);
            add(found, text(doc.get("title")), texts(doc.get("author_name")),
                    texts(doc.get("publisher")).stream().findFirst().orElse(null), year, code, null, false);
        }
        return found;
    }

    static List<Reference> fromBrasilApi(String json, String isbn) {
        Map<?, ?> book = parse(json);
        List<Reference> found = new ArrayList<>();
        String subtitle = text(book.get("subtitle"));
        String title = text(book.get("title"));
        add(found, title == null || subtitle == null ? title : title + ": " + subtitle, texts(book.get("authors")),
                text(book.get("publisher")), book.get("year"), isbn, null, false);
        return found;
    }

    static List<Reference> fromCrossref(String json) {
        List<Reference> found = new ArrayList<>();
        if (!(parse(json).get("message") instanceof Map<?, ?> work)) {
            return found;
        }
        List<String> authors = maps(work.get("author")).stream()
                .map(a -> a.get("family") == null ? text(a.get("name"))
                        : (a.get("given") == null ? "" : a.get("given") + " ") + a.get("family"))
                .filter(java.util.Objects::nonNull).toList();
        Object year = null;
        if (work.get("issued") instanceof Map<?, ?> issued && issued.get("date-parts") instanceof List<?> dates
                && !dates.isEmpty() && dates.getFirst() instanceof List<?> date && !date.isEmpty()) {
            year = date.getFirst();
        }
        String type = text(work.get("type"));
        boolean book = type != null && type.contains("book") && !type.contains("chapter");
        // An article is known by its journal, a book by its publisher.
        String where = texts(work.get("container-title")).stream().findFirst().orElse(text(work.get("publisher")));
        add(found, texts(work.get("title")).stream().findFirst().orElse(null), authors, where, year, null,
                text(work.get("DOI")), !book);
        return found;
    }

    private static void add(List<Reference> found, String title, List<String> authors, String publisher, Object year,
                            String isbn, String doi, boolean article) {
        if (title == null) {
            return;
        }
        Reference work = new Reference(Reference.idOf(isbn, doi, title), title.strip(),
                authors.isEmpty() ? null : authors.stream().distinct().collect(Collectors.joining("; ")), publisher,
                year == null ? null : year.toString(), isbn, doi, article, false);
        if (found.stream().noneMatch(work::sameAs)) {
            found.add(work);
        }
    }

    /** JSON is YAML too. */
    private static Map<?, ?> parse(String json) {
        return new Load(LoadSettings.builder().setCodePointLimit(20_000_000).build()).loadFromString(json)
                instanceof Map<?, ?> map ? map : Map.of();
    }

    private static List<Map<?, ?>> maps(Object value) {
        List<Map<?, ?>> found = new ArrayList<>();
        if (value instanceof List<?> list) {
            list.forEach(item -> {
                if (item instanceof Map<?, ?> map) {
                    found.add(map);
                }
            });
        }
        return found;
    }

    private static List<String> texts(Object value) {
        return value instanceof List<?> list
                ? list.stream().filter(java.util.Objects::nonNull).map(Object::toString).toList() : List.of();
    }

    private static String text(Object value) {
        return value == null || value.toString().isBlank() ? null : value.toString().strip();
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    /** The answer, or null when the work is not known there. */
    private String get(String url) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15)).GET().build();
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() == 404) {
                return null;
            }
            if (response.statusCode() / 100 != 2) {
                throw new IOException("HTTP " + response.statusCode());
            }
            return response.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
    }
}
