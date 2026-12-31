package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarSettings;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardTree;
import io.github.luanfrombrazil.kvasir.card.NoteColor;
import io.github.luanfrombrazil.kvasir.home.HomeView;
import io.github.luanfrombrazil.kvasir.library.LibraryItem;
import io.github.luanfrombrazil.kvasir.shelf.ShelfView;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.FileElement;
import javafx.scene.paint.Color;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Turns the Biblioteca, the reading positions and the cards linked to each file into what the
 * shelf and the start page show. Neither of them sees a Card or a file.
 */
final class ShelfBridge {

    /** The colors of the covers in the screens, picked by the title so a book keeps its color. */
    private static final List<Color> COVERS = List.of(
            "#2f5d8a", "#8a3b2f", "#b07d12", "#1f6f78", "#2f6b4f", "#c4572f", "#5b3f8a", "#1d4f8f",
            "#7a2f55", "#3a6b2a", "#4a4a52", "#9a6a1f", "#6a3a8a", "#a33a3a", "#34607a", "#3a4f6a")
            .stream().map(Color::web).toList();

    private ShelfBridge() {
    }

    /** Where reading stopped in one document, as kept in .kvasir/reading.yaml. */
    record Reading(int page, int pages, double progress, boolean done, long opened, List<ShelfView.Mark> marks) {
        static final Reading NONE = new Reading(0, 0, 0, false, 0, List.of());

        @SuppressWarnings("unchecked")
        static Reading of(Object data) {
            if (!(data instanceof Map<?, ?> map)) {
                return NONE;
            }
            List<ShelfView.Mark> marks = new ArrayList<>();
            if (map.get("marks") instanceof List<?> list) {
                for (Object entry : list) {
                    if (entry instanceof Map<?, ?> mark && mark.get("at") instanceof Number at) {
                        // The reader keeps the color itself ("#F2D16B"); older marks keep the name of the note color.
                        Object kept = mark.get("color");
                        NoteColor color = NoteColor.fromKey(kept);
                        Color paint = kept instanceof String text && text.startsWith("#") ? Color.web(text)
                                : Color.web((color == null ? NoteColor.YELLOW : color).hex());
                        marks.add(new ShelfView.Mark(at.doubleValue(), paint));
                    }
                }
            }
            return new Reading(number(map.get("page")), number(map.get("pages")),
                    map.get("progress") instanceof Number p ? p.doubleValue() : 0,
                    Boolean.TRUE.equals(map.get("done")),
                    map.get("opened") instanceof Number t ? t.longValue() : 0, marks);
        }

        private static int number(Object value) {
            return value instanceof Number n ? n.intValue() : 0;
        }
    }

    private record Linked(Track track, Card card) {
    }

    static List<ShelfView.Book> books(Path library, List<LibraryItem> items, Map<String, Path> covers,
                                      Map<String, Object> kinds, Map<String, Object> reading,
                                      List<Track> tracks, Map<String, FileElement> elements,
                                      Function<FileElement, Path> location) {
        List<ShelfView.Book> books = new ArrayList<>();
        for (LibraryItem item : items) {
            String key = item.key(library);
            Reading read = Reading.of(reading.get(key));
            // The kind chosen on the shelf wins over the one guessed from the folder.
            LibraryItem.Kind kind = item.kind();
            if (kinds.get(key) instanceof String chosen) {
                try {
                    kind = LibraryItem.Kind.valueOf(chosen);
                } catch (IllegalArgumentException unknown) {
                    // keeps the guess
                }
            }
            List<Linked> linked = linkedCards(item.file(), key, tracks, elements, location);
            Track track = linked.isEmpty() ? null : linked.getFirst().track();
            // An EPUB keeps the pages its reader counted, so "p. 12 de 300" counts in one way; until it is
            // opened, the estimate from its text.
            int pages = item.format() == LibraryItem.Format.EPUB
                    ? (read.pages() > 0 ? read.pages() : item.pages())
                    : item.pages() > 0 ? item.pages() : read.pages();
            double progress = read.done() ? 1 : read.progress() > 0 ? read.progress()
                    : pages > 0 && read.page() > 0 ? Math.min(1, (double) read.page() / pages) : 0;
            Path parent = library.relativize(item.file()).getParent();
            String where = library.getFileName() + (parent == null ? "" : " / " + parent.toString().replace('\\', '/').replace("/", " / "));
            books.add(new ShelfView.Book(key, kind(kind), item.title(), item.author(), item.format().name(),
                    item.publisher(), item.year(), pages, track == null ? null : track.name(),
                    track == null ? null : CalendarBridge.color(track), cover(item.title()),
                    covers.containsKey(key) ? covers.get(key).toUri().toString() : null, progress, read.page(),
                    read.done(), read.marks(), item.file().getFileName().toString(), where,
                    linked.stream().map(l -> l.card().title()).distinct().toList(), item.summary(), item.doi(),
                    kind == LibraryItem.Kind.ARTICLE ? bibtex(item) : null, language(item.language()),
                    item.added() > 0 ? java.time.Instant.ofEpochMilli(item.added())
                            .atZone(CalendarSettings.appZone()).toLocalDate() : null));
        }
        books.addAll(missing(books, tracks));
        return books;
    }

    /**
     * The works of the bibliographies that have no file in the Biblioteca (M-33), as the AI proposes
     * a reference book the user does not have: one ghost each, with the cards that cite it.
     */
    static List<ShelfView.Book> missing(List<ShelfView.Book> present, List<Track> tracks) {
        java.util.Set<String> have = new java.util.HashSet<>();
        present.forEach(book -> have.add(book.id()));
        Map<String, ShelfView.Book> ghosts = new java.util.LinkedHashMap<>();
        for (Track track : tracks) {
            for (Card card : CardTree.all(track.cards())) {
                var works = card.property(io.github.luanfrombrazil.kvasir.property.BibliographyProperty.class)
                        .map(io.github.luanfrombrazil.kvasir.property.BibliographyProperty::works).orElse(List.of());
                for (var work : works) {
                    if (have.contains(work.key())) {
                        continue;
                    }
                    ShelfView.Book before = ghosts.get(work.key());
                    List<String> cards = new ArrayList<>(before == null ? List.of() : before.linkedCards());
                    if (!cards.contains(card.title())) {
                        cards.add(card.title());
                    }
                    ghosts.put(work.key(), ShelfView.Book.missing(work.key(), work.title(), work.author(),
                            before == null ? track.name() : before.trackName(),
                            before == null ? CalendarBridge.color(track) : before.trackColor(), cards));
                }
            }
        }
        return new ArrayList<>(ghosts.values());
    }

    /** Continuar lendo: the documents opened last that are not finished, latest first. */
    static List<HomeView.Reading> continueReading(List<ShelfView.Book> books, Map<String, Object> reading, int limit) {
        return books.stream()
                .filter(book -> !book.done())
                .filter(book -> Reading.of(reading.get(book.id())).opened() > 0)
                .sorted(Comparator.comparingLong((ShelfView.Book book) -> Reading.of(reading.get(book.id())).opened()).reversed())
                .limit(limit)
                .map(book -> new HomeView.Reading(book.id(), book.title(), book.author() == null ? "" : book.author(),
                        book.cover(), book.coverImage(), book.progress(), book.page() > 0 && book.pages() > 0 ? "p. " + book.page()
                        : Math.round(book.progress() * 100) + "%"))
                .toList();
    }

    /** "pt-BR" becomes "Português", "en" "Inglês"; a code Java does not know stays as it is. */
    static String language(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        java.util.Locale locale = java.util.Locale.forLanguageTag(code.strip().replace('_', '-'));
        String name = locale.getDisplayLanguage(java.util.Locale.of("pt", "BR"));
        if (name.isBlank() || name.equalsIgnoreCase(locale.getLanguage())) {
            return code.strip();
        }
        return name.substring(0, 1).toUpperCase(java.util.Locale.of("pt", "BR")) + name.substring(1);
    }

    static Color cover(String title) {
        return COVERS.get(Math.floorMod(title.hashCode(), COVERS.size()));
    }

    static LibraryItem.Kind kind(ShelfView.Kind kind) {
        return switch (kind) {
            case BOOK -> LibraryItem.Kind.BOOK;
            case SLIDES -> LibraryItem.Kind.SLIDES;
            case ARTICLE -> LibraryItem.Kind.ARTICLE;
        };
    }

    private static ShelfView.Kind kind(LibraryItem.Kind kind) {
        return switch (kind) {
            case BOOK -> ShelfView.Kind.BOOK;
            case SLIDES -> ShelfView.Kind.SLIDES;
            case ARTICLE -> ShelfView.Kind.ARTICLE;
        };
    }

    /** The track of the first card linked to the work, the one the shelf shows on it; null when none is. */
    static Track track(Path file, String key, List<Track> tracks, Map<String, FileElement> elements,
                       Function<FileElement, Path> location) {
        List<Linked> linked = linkedCards(file, key, tracks, elements, location);
        return linked.isEmpty() ? null : linked.getFirst().track();
    }

    /**
     * The cards whose links point at the file (D-85: the notes only keep a link to it), and those
     * whose Bibliografia has the work; a work with no file only has the latter.
     */
    private static List<Linked> linkedCards(Path file, String key, List<Track> tracks, Map<String, FileElement> elements,
                                            Function<FileElement, Path> location) {
        List<String> ids = file == null ? List.of() : elements.values().stream()
                .filter(element -> samePath(location.apply(element), file))
                .map(FileElement::id)
                .toList();
        List<Linked> found = new ArrayList<>();
        for (Track track : tracks) {
            collect(track, track.cards(), ids, key, found);
        }
        return found;
    }

    private static void collect(Track track, List<Card> cards, List<String> ids, String key, List<Linked> into) {
        for (Card card : CardTree.all(cards)) {
            if (card.links().stream().anyMatch(ids::contains) || card.property(
                    io.github.luanfrombrazil.kvasir.property.BibliographyProperty.class)
                    .map(b -> b.has(key)).orElse(false)) {
                into.add(new Linked(track, card));
            }
        }
    }

    private static boolean samePath(Path a, Path b) {
        try {
            return a.toAbsolutePath().normalize().equals(b.toAbsolutePath().normalize());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The BibTeX key of a work: the surname of its first author and the year, as in stewart2013. */
    static String citeKey(LibraryItem item) {
        return io.github.luanfrombrazil.kvasir.bibliography.BibFile.citeKey(item.author(), item.year());
    }

    /** A plain @article entry from what the file says about itself. */
    static String bibtex(LibraryItem item) {
        StringBuilder entry = new StringBuilder("@article{").append(citeKey(item)).append(",\n");
        entry.append("  title = {").append(item.title()).append("},\n");
        if (item.author() != null) {
            entry.append("  author = {").append(item.author()).append("},\n");
        }
        if (item.year() != null) {
            entry.append("  year = {").append(item.year()).append("},\n");
        }
        if (item.doi() != null) {
            entry.append("  doi = {").append(item.doi()).append("},\n");
        }
        return entry.append("}").toString();
    }
}
