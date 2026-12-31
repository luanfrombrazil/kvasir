package io.github.luanfrombrazil.kvasir.flashcard;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The session's line (5.11): the learning items already due, then the reviews due, then the new
 * ones, within the limits of the day. Buried items wait for their day.
 */
public final class Study {

    /** A flashcard, as the session sees it: its id and the item of each question it asks. */
    public record Source(String flashcardId, List<ReviewItem> items) {
    }

    /** One question to ask: the flashcard and the item. */
    public record Entry(String flashcardId, ReviewItem item) {
    }

    /** What the top of the Baralho counts for today. */
    public record Today(int fresh, int learning, int review) {

        public int total() {
            return fresh + learning + review;
        }
    }

    private Study() {
    }

    public static List<Entry> queue(List<Source> sources, Instant now, LocalDate today, int newLimit, int reviewLimit) {
        return queue(sources, now, today, newLimit, reviewLimit, FlashcardSettings.AFTER, false);
    }

    /**
     * The line with the new cards after the reviews, before them or spread among them, and the
     * reviews and the new cards shuffled when asked: the same way all day, so the line does not
     * change between two openings.
     */
    public static List<Entry> queue(List<Source> sources, Instant now, LocalDate today, int newLimit, int reviewLimit,
                                    String newOrder, boolean shuffle) {
        List<Entry> learning = new ArrayList<>();
        List<Entry> reviews = new ArrayList<>();
        List<Entry> fresh = new ArrayList<>();
        for (Source source : sources) {
            for (ReviewItem item : source.items()) {
                if (!item.dueAt(now, today)) {
                    continue;
                }
                Entry entry = new Entry(source.flashcardId(), item);
                switch (item.phase()) {
                    case NEW -> fresh.add(entry);
                    case REVIEW -> reviews.add(entry);
                    default -> learning.add(entry);
                }
            }
        }
        Comparator<Entry> byDue = Comparator.comparing(e -> e.item().due() == null ? now : e.item().due());
        learning.sort(byDue);
        reviews.sort(byDue);
        List<Entry> due = new ArrayList<>(reviews.subList(0, Math.min(reviews.size(), Math.max(0, reviewLimit))));
        List<Entry> newOnes = new ArrayList<>(fresh.subList(0, Math.min(fresh.size(), Math.max(0, newLimit))));
        if (shuffle) {
            java.util.Random random = new java.util.Random(today.toEpochDay());
            java.util.Collections.shuffle(due, random);
            java.util.Collections.shuffle(newOnes, random);
        }
        List<Entry> line = new ArrayList<>(learning);
        switch (newOrder) {
            case FlashcardSettings.BEFORE -> {
                line.addAll(newOnes);
                line.addAll(due);
            }
            case FlashcardSettings.MIXED -> line.addAll(mixed(due, newOnes));
            default -> {
                line.addAll(due);
                line.addAll(newOnes);
            }
        }
        return line;
    }

    /** The new cards spread evenly among the reviews. */
    static List<Entry> mixed(List<Entry> due, List<Entry> fresh) {
        List<Entry> line = new ArrayList<>();
        int total = due.size() + fresh.size();
        int r = 0;
        int n = 0;
        for (int i = 0; i < total; i++) {
            // Take a new card when it is behind its share of the line.
            boolean takeNew = n < fresh.size() && (r >= due.size() || (long) n * total < (long) i * fresh.size() + fresh.size() / 2);
            line.add(takeNew ? fresh.get(n++) : due.get(r++));
        }
        return line;
    }

    /** How many of each kind the line of today has. */
    public static Today today(List<Entry> line) {
        int fresh = 0;
        int learning = 0;
        int review = 0;
        for (Entry entry : line) {
            switch (entry.item().phase()) {
                case NEW -> fresh++;
                case REVIEW -> review++;
                default -> learning++;
            }
        }
        return new Today(fresh, learning, review);
    }

    /**
     * The line after an answer: the item answered leaves it, and comes back at its place by time
     * when it is due again within the learning steps of today.
     */
    public static List<Entry> answered(List<Entry> line, Entry entry, ReviewItem next, LocalDate today,
                                       java.util.function.Function<Instant, LocalDate> studyDay) {
        List<Entry> rest = new ArrayList<>(line);
        rest.removeIf(e -> e.flashcardId().equals(entry.flashcardId()) && e.item().key().equals(entry.item().key()));
        if ((next.phase() == Phase.LEARNING || next.phase() == Phase.RELEARNING) && next.due() != null
                && !studyDay.apply(next.due()).isAfter(today)) {
            int at = 0;
            while (at < rest.size() && rest.get(at).item().phase() != Phase.NEW && rest.get(at).item().phase() != Phase.REVIEW
                    && rest.get(at).item().due() != null && !rest.get(at).item().due().isAfter(next.due())) {
                at++;
            }
            // Nothing else before it: it waits behind the others, so the same question is not asked twice in a row.
            rest.add(rest.isEmpty() ? 0 : Math.max(at, Math.min(rest.size(), 1)), new Entry(entry.flashcardId(), next));
        }
        return rest;
    }
}
