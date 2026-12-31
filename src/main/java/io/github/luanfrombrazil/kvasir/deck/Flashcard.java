package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.flashcard.Answer;
import io.github.luanfrombrazil.kvasir.flashcard.Cloze;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardType;
import io.github.luanfrombrazil.kvasir.flashcard.ReviewItem;
import io.github.luanfrombrazil.kvasir.flashcard.ReviewItems;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One flashcard of a deck (2.3.3, D-115). Every type keeps its text in the front and the back, so
 * changing the type carries the text over: the Lacuna's text is the front, the Oclusão's Pergunta
 * is the front and its Resposta the back. Each question it asks has its own schedule; the history
 * is of the flashcard as one thing.
 */
public final class Flashcard {

    /** One alternative of Alternativas. */
    public record Choice(String text, boolean correct) {
    }

    /** How a region of the Oclusão is covered. */
    public enum Cover {
        OUTLINE("Contorno"), BLUR("Borrar"), HATCH("Hachurar"), GRID("Quadricular");

        private final String label;

        Cover(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        static Cover fromKey(Object key) {
            for (Cover cover : values()) {
                if (cover.key().equals(key)) {
                    return cover;
                }
            }
            return OUTLINE;
        }
    }

    /**
     * A covered region of the picture, in fractions of its width and height. Its id names its question, so
     * taking out another region leaves it its own schedule.
     */
    public record Region(String id, double x, double y, double width, double height, Cover cover) {

        /** A region just drawn, with an id of its own. */
        public Region(double x, double y, double width, double height, Cover cover) {
            this(UUID.randomUUID().toString().substring(0, 8), x, y, width, height, cover);
        }

        /** The question it asks. */
        public String key() {
            return "r:" + id;
        }

        /** The same region under another cover. */
        public Region covered(Cover other) {
            return new Region(id, x, y, width, height, other);
        }
    }


    /** One answer given, for the Histórico. */
    public record Review(Instant at, String key, Answer answer, double interval) {
    }

    /** A question named by its place, as gaps ("c1", from 1) and regions ("r0", from 0) were before. */
    private static final Pattern NUMBERED = Pattern.compile("([cr])(\\d{1,4})");

    private final String id;
    private FlashcardType type = FlashcardType.BASIC;
    private String front = "";
    private String back = "";
    private boolean inverter;
    private final List<Choice> choices = new ArrayList<>();
    private String image;
    private final List<Region> regions = new ArrayList<>();
    private final List<String> frontImages = new ArrayList<>();
    private final List<String> backImages = new ArrayList<>();
    private boolean suspended;
    /** Forgotten too often (a sanguessuga), marked so the user sees to it. */
    private boolean leech;
    private final Map<String, ReviewItem> items = new LinkedHashMap<>();
    private final List<Review> history = new ArrayList<>();

    public Flashcard() {
        this(UUID.randomUUID().toString());
    }

    public Flashcard(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public FlashcardType type() {
        return type;
    }

    /** Changes the type; the front and the back stay, so the text goes to the fields of the new type. */
    public void setType(FlashcardType type) {
        this.type = type == null ? FlashcardType.BASIC : type;
    }

    public String front() {
        return front;
    }

    public void setFront(String front) {
        this.front = front == null ? "" : front;
    }

    public String back() {
        return back;
    }

    public void setBack(String back) {
        this.back = back == null ? "" : back;
    }

    /** Básico: also asks from the back to the front. */
    public boolean inverter() {
        return inverter;
    }

    public void setInverter(boolean inverter) {
        this.inverter = inverter;
    }

    public List<Choice> choices() {
        return choices;
    }

    /** The picture of the Oclusão, as a path of the vault, or null. */
    public String image() {
        return image;
    }

    public void setImage(String image) {
        this.image = image;
    }

    public List<Region> regions() {
        return regions;
    }

    /** Pictures on the front, as paths of the vault. */
    public List<String> frontImages() {
        return frontImages;
    }

    /** Pictures on the back, as paths of the vault. */
    public List<String> backImages() {
        return backImages;
    }

    /** The questions the type asks: the front (and the back, inverted), each gap, or each region. */
    public List<String> keys() {
        return switch (type) {
            case BASIC -> inverter ? List.of("front", "back") : List.of("front");
            case TYPE_ANSWER, CHOICE -> List.of("front");
            case CLOZE -> Cloze.keys(front);
            case OCCLUSION -> regions.stream().map(Region::key).toList();
        };
    }

    /** The item of a question; a question never answered is new. */
    public ReviewItem item(String key) {
        return items.getOrDefault(key, ReviewItem.fresh(key));
    }

    public void setItem(ReviewItem item) {
        items.put(item.key(), item);
    }

    /** The items of the questions the type asks now, in order. */
    public List<ReviewItem> reviewItems() {
        return keys().stream().map(this::item).toList();
    }

    /** The question asked first: the earliest due, a new one counting as due now. */
    public ReviewItem first(Instant now) {
        return reviewItems().stream()
                .min(Comparator.comparing((ReviewItem item) -> item.due() == null ? now : item.due()))
                .orElse(null);
    }

    /** An answer of the session: the item as the scheduler left it, and the line of the history. */
    public void answered(ReviewItem item, Answer answer, Instant at) {
        setItem(item);
        history.add(new Review(at, item.key(), answer, item.interval()));
    }

    public List<Review> history() {
        return history;
    }

    /** Suspenso: out of the review, with its progress kept. */
    public boolean suspended() {
        return suspended;
    }

    public boolean leech() {
        return leech;
    }

    public void setLeech(boolean leech) {
        this.leech = leech;
    }

    public void setSuspended(boolean suspended) {
        this.suspended = suspended;
    }

    /** Whether any of its questions was ever answered, or marked as studied. */
    public boolean studied() {
        return reviewItems().stream().anyMatch(i -> i.phase() != io.github.luanfrombrazil.kvasir.flashcard.Phase.NEW);
    }

    /**
     * Marcar como estudado: each new question goes to review, due tomorrow; Não estudado: every question
     * new again, the history kept.
     */
    public void markStudied(boolean studied, Instant now) {
        if (!studied) {
            items.clear();
            return;
        }
        for (ReviewItem item : reviewItems()) {
            if (item.phase() == io.github.luanfrombrazil.kvasir.flashcard.Phase.NEW) {
                setItem(new ReviewItem(item.key(), io.github.luanfrombrazil.kvasir.flashcard.Phase.REVIEW,
                        now.plus(java.time.Duration.ofDays(1)), 1, 0, ReviewItem.START_EASE, 1, 5, 0, 0, null, now));
            }
        }
    }

    /** Reiniciar: as if never studied, with no history. */
    public void reset() {
        leech = false;
        items.clear();
        history.clear();
    }

    /** A copy with its own id: with its progress, or new when fresh is true. */
    public Flashcard copy(boolean fresh) {
        Map<String, Object> data = toData();
        data.remove("id");
        if (fresh) {
            data.remove("items");
            data.remove("history");
            data.remove("suspended");
            data.remove("leech");
        }
        return fromData(data);
    }

    Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", id);
        data.put("type", type.key());
        put(data, "front", front);
        put(data, "back", back);
        if (inverter) {
            data.put("inverter", true);
        }
        if (!choices.isEmpty()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (Choice choice : choices) {
                Map<String, Object> c = new LinkedHashMap<>();
                c.put("text", choice.text());
                if (choice.correct()) {
                    c.put("correct", true);
                }
                list.add(c);
            }
            data.put("choices", list);
        }
        if (image != null) {
            data.put("image", image);
        }
        if (!regions.isEmpty()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (Region region : regions) {
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("id", region.id());
                r.put("x", region.x());
                r.put("y", region.y());
                r.put("w", region.width());
                r.put("h", region.height());
                r.put("cover", region.cover().key());
                list.add(r);
            }
            data.put("regions", list);
        }
        if (!frontImages.isEmpty()) {
            data.put("frontImages", new ArrayList<>(frontImages));
        }
        if (!backImages.isEmpty()) {
            data.put("backImages", new ArrayList<>(backImages));
        }
        if (leech) {
            data.put("leech", true);
        }
        if (suspended) {
            data.put("suspended", true);
        }
        Map<String, Object> stored = new LinkedHashMap<>();
        for (ReviewItem item : items.values()) {
            if (ReviewItems.worthKeeping(item)) {
                stored.put(item.key(), ReviewItems.toData(item));
            }
        }
        if (!stored.isEmpty()) {
            data.put("items", stored);
        }
        if (!history.isEmpty()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (Review review : history) {
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("at", review.at().toString());
                r.put("key", review.key());
                r.put("answer", review.answer().grade());
                r.put("interval", review.interval());
                list.add(r);
            }
            data.put("history", list);
        }
        return data;
    }

    static Flashcard fromData(Map<?, ?> data) {
        Object id = data.get("id");
        Flashcard flashcard = id == null ? new Flashcard() : new Flashcard(id.toString());
        flashcard.read(data);
        return flashcard;
    }

    /**
     * Becomes the other version of itself, as another computer left it, keeping its own object for
     * whoever holds it (an editor, a review in progress).
     */
    void takeFrom(Flashcard other) {
        choices.clear();
        regions.clear();
        frontImages.clear();
        backImages.clear();
        items.clear();
        history.clear();
        read(other.toData());
    }

    private void read(Map<?, ?> data) {
        type = FlashcardType.fromKey(data.get("type"));
        front = text(data.get("front"));
        back = text(data.get("back"));
        inverter = Boolean.TRUE.equals(data.get("inverter"));
        if (data.get("choices") instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> c) {
                    choices.add(new Choice(text(c.get("text")), Boolean.TRUE.equals(c.get("correct"))));
                }
            }
        }
        image = data.get("image") == null ? null : data.get("image").toString();
        if (data.get("regions") instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> r) {
                    double x = ReviewItems.number(r.get("x"));
                    double y = ReviewItems.number(r.get("y"));
                    double w = ReviewItems.number(r.get("w"));
                    double h = ReviewItems.number(r.get("h"));
                    Cover cover = Cover.fromKey(r.get("cover"));
                    // One saved before regions had ids takes its place as id, the same at every reading.
                    String region = r.get("id") == null ? String.valueOf(regions.size()) : r.get("id").toString();
                    regions.add(new Region(region, x, y, w, h, cover));
                }
            }
        }
        suspended = Boolean.TRUE.equals(data.get("suspended"));
        leech = Boolean.TRUE.equals(data.get("leech"));
        strings(data.get("frontImages"), frontImages);
        strings(data.get("backImages"), backImages);
        if (data.get("items") instanceof Map<?, ?> found) {
            found.forEach((key, value) -> {
                if (key != null && value instanceof Map<?, ?> item) {
                    String name = named(key.toString());
                    items.merge(name, ReviewItems.fromData(name, item), Flashcard::later);
                }
            });
        }
        if (data.get("history") instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> r) {
                    Instant at = ReviewItems.instant(r.get("at"));
                    int grade = (int) ReviewItems.number(r.get("answer"));
                    if (at != null && grade >= 1 && grade <= 4) {
                        history.add(new Review(at, named(text(r.get("key"))), Answer.values()[grade - 1],
                                ReviewItems.number(r.get("interval"))));
                    }
                }
            }
        }
    }

    /** Of two items of one question (by its place and by its name), the one answered last. */
    private static ReviewItem later(ReviewItem one, ReviewItem other) {
        return other.last() != null && (one.last() == null || other.last().isAfter(one.last())) ? other : one;
    }

    /** The name of a question kept by its place, as files had it before; any other name as it is. */
    private String named(String key) {
        Matcher numbered = NUMBERED.matcher(key);
        if (!numbered.matches()) {
            return key;
        }
        int place = Integer.parseInt(numbered.group(2));
        if (numbered.group(1).equals("c")) {
            List<String> gaps = Cloze.keys(front);
            return place >= 1 && place <= gaps.size() ? gaps.get(place - 1) : key;
        }
        return place < regions.size() ? regions.get(place).key() : key;
    }

    private static void strings(Object value, List<String> into) {
        if (value instanceof List<?> list) {
            list.stream().filter(java.util.Objects::nonNull).map(Object::toString).forEach(into::add);
        }
    }

    private static String text(Object value) {
        return value == null ? "" : value.toString();
    }

    private static void put(Map<String, Object> data, String key, String value) {
        if (value != null && !value.isEmpty()) {
            data.put(key, value);
        }
    }
}
