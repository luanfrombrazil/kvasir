package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.flashcard.ReviewItem;
import io.github.luanfrombrazil.kvasir.flashcard.Study;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * A deck of flashcards (2.3.3, D-115): an object of its own, of one track, studied as in Anki.
 * It may be linked to cards of the track, and most decks are not. It shows in a graph only where
 * it was put, through Adicionar › Baralho.
 */
public final class Deck {

    /**
     * Where the deck was put in a graph.
     *
     * @param parent the card whose inner graph holds it, or null for the top of the track
     */
    public record Placement(String parent, double x, double y) {
    }

    private final String id;
    private String name;
    private String color;
    private String track;
    private final List<Placement> placements = new ArrayList<>();
    private final Set<String> cards = new LinkedHashSet<>();
    private final List<Flashcard> flashcards = new ArrayList<>();

    public Deck(String track, String name) {
        this(UUID.randomUUID().toString(), track, name);
    }

    public Deck(String id, String track, String name) {
        this.id = id;
        this.track = track;
        this.name = name == null ? "" : name;
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name == null ? "" : name;
    }

    /** The color of the spine, as #rrggbb, or null for the default. */
    public String color() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    public String track() {
        return track;
    }

    public void setTrack(String track) {
        this.track = track;
    }

    public List<Placement> placements() {
        return placements;
    }

    /** Where it is in this graph, or null when it was not put there. */
    public Placement placementIn(String parent) {
        return placements.stream().filter(p -> Objects.equals(p.parent(), parent)).findFirst().orElse(null);
    }

    /** Puts it in a graph, or moves it there. */
    public void place(String parent, double x, double y) {
        placements.removeIf(p -> Objects.equals(p.parent(), parent));
        placements.add(new Placement(parent, x, y));
    }

    /** Takes it out of a graph; the deck itself stays. */
    public void unplace(String parent) {
        placements.removeIf(p -> Objects.equals(p.parent(), parent));
    }

    /** The ids of the linked cards, zero or more. */
    public Set<String> cards() {
        return cards;
    }

    public List<Flashcard> flashcards() {
        return flashcards;
    }

    public Flashcard flashcard(String flashcardId) {
        return flashcards.stream().filter(f -> f.id().equals(flashcardId)).findFirst().orElse(null);
    }

    /** What the session reads: each flashcard with the items of its questions. */
    public List<Study.Source> sources() {
        return flashcards.stream().filter(f -> !f.suspended())
                .map(f -> new Study.Source(f.id(), f.reviewItems())).toList();
    }

    /** The counts of today, within the limits of the day. */
    public Study.Today today(Instant now, LocalDate day, int newLimit, int reviewLimit) {
        return Study.today(Study.queue(sources(), now, day, newLimit, reviewLimit));
    }

    /** Whether nothing is due today. */
    public boolean upToDate(Instant now, LocalDate day, int newLimit, int reviewLimit) {
        return today(now, day, newLimit, reviewLimit).total() == 0;
    }

    /** All the items of its questions, for counting. */
    public List<ReviewItem> reviewItems() {
        return flashcards.stream().flatMap(f -> f.reviewItems().stream()).toList();
    }

    /** Colar: a deck of the same name and flashcards, each new, in this track, in no graph and linked to no card. */
    public Deck copy(String track, String name) {
        Deck copy = new Deck(track, name);
        copy.color = color;
        flashcards.forEach(f -> copy.flashcards.add(f.copy(true)));
        return copy;
    }

    Map<String, Object> toData(int version) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("version", version);
        data.put("id", id);
        data.put("track", track);
        data.put("name", name);
        if (color != null) {
            data.put("color", color);
        }
        if (!placements.isEmpty()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (Placement placement : placements) {
                Map<String, Object> p = new LinkedHashMap<>();
                if (placement.parent() != null) {
                    p.put("parent", placement.parent());
                }
                p.put("x", placement.x());
                p.put("y", placement.y());
                list.add(p);
            }
            data.put("placements", list);
        }
        data.put("cards", new ArrayList<>(cards));
        List<Map<String, Object>> list = new ArrayList<>();
        flashcards.forEach(f -> list.add(f.toData()));
        data.put("flashcards", list);
        return data;
    }

    static Deck fromData(Map<?, ?> data) {
        Object id = data.get("id");
        Deck deck = new Deck(id == null ? UUID.randomUUID().toString() : id.toString(),
                data.get("track") == null ? null : data.get("track").toString(),
                data.get("name") == null ? "" : data.get("name").toString());
        deck.color = data.get("color") == null ? null : data.get("color").toString();
        if (data.get("placements") instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> p) {
                    deck.placements.add(new Placement(p.get("parent") == null ? null : p.get("parent").toString(),
                            number(p.get("x")), number(p.get("y"))));
                }
            }
        }
        if (data.get("cards") instanceof List<?> list) {
            list.stream().filter(Objects::nonNull).map(Object::toString).forEach(deck.cards::add);
        }
        if (data.get("flashcards") instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> f) {
                    deck.flashcards.add(Flashcard.fromData(f));
                }
            }
        }
        return deck;
    }

    /**
     * Becomes the other version of itself, as another computer left it (a pull, Baixar), keeping
     * its own object and those of its flashcards for whoever holds them: the page, a review, an
     * editor. The next change made in the app goes into what came from outside.
     */
    public void takeFrom(Deck other) {
        name = other.name;
        color = other.color;
        track = other.track;
        placements.clear();
        placements.addAll(other.placements);
        cards.clear();
        cards.addAll(other.cards);
        Map<String, Flashcard> mine = new HashMap<>();
        flashcards.forEach(f -> mine.put(f.id(), f));
        List<Flashcard> now = new ArrayList<>();
        for (Flashcard theirs : other.flashcards) {
            // Taken out once used: a file listing an id twice keeps two flashcards, as it did before.
            Flashcard kept = mine.remove(theirs.id());
            if (kept == null) {
                now.add(theirs);
            } else {
                kept.takeFrom(theirs);
                now.add(kept);
            }
        }
        flashcards.clear();
        flashcards.addAll(now);
    }

    private static double number(Object value) {
        return value instanceof Number n ? n.doubleValue() : 0;
    }
}
