package io.github.luanfrombrazil.secondbrain.flashcard;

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
        List<Entry> line = new ArrayList<>(learning);
        line.addAll(reviews.subList(0, Math.min(reviews.size(), Math.max(0, reviewLimit))));
        line.addAll(fresh.subList(0, Math.min(fresh.size(), Math.max(0, newLimit))));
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
                                       java.time.ZoneId zone) {
        List<Entry> rest = new ArrayList<>(line);
        rest.removeIf(e -> e.flashcardId().equals(entry.flashcardId()) && e.item().key().equals(entry.item().key()));
        if ((next.phase() == Phase.LEARNING || next.phase() == Phase.RELEARNING) && next.due() != null
                && !next.due().atZone(zone).toLocalDate().isAfter(today)) {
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
