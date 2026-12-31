package io.github.luanfrombrazil.kvasir.flashcard;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * A study session (5.11): the line of today, one question at a time. Each answer gives the item
 * its next state, which the caller keeps in the card; an item still learning today comes back.
 */
public final class StudySession {

    private final Scheduler scheduler;
    /** The day of study of a moment, which turns at the hour set in Configurações, not at midnight. */
    private final Function<Instant, LocalDate> studyDay;
    private List<Study.Entry> line;
    private int done;

    public StudySession(List<Study.Entry> line, Scheduler scheduler, Function<Instant, LocalDate> studyDay) {
        this.line = List.copyOf(line);
        this.scheduler = scheduler;
        this.studyDay = studyDay;
    }

    public boolean finished() {
        return line.isEmpty();
    }

    /** The question asked now, or null when the session is over. */
    public Study.Entry current() {
        return line.isEmpty() ? null : line.getFirst();
    }

    /** Which question of today this is, counting from 1. */
    public int position() {
        return done + 1;
    }

    /** The questions of today: the answers given and the questions still in the line, a learning one again. */
    public int total() {
        return done + line.size();
    }

    public int remaining() {
        return line.size();
    }

    /** What each button shows: how long until the question comes back with that answer. */
    public Map<Answer, String> waits(Instant now) {
        Map<Answer, String> waits = new EnumMap<>(Answer.class);
        Study.Entry entry = current();
        if (entry != null) {
            for (Answer answer : Answer.values()) {
                Duration wait = scheduler.wait(entry.item(), answer, now);
                waits.put(answer, wait.toSeconds() <= 60 ? "< 1 min" : Scheduler.describe(wait));
            }
        }
        return waits;
    }

    /** Answers the current question: its next item, which the line takes back if it is due again today. */
    public Study.Entry answer(Answer answer, Instant now) {
        Study.Entry entry = current();
        if (entry == null) {
            throw new IllegalStateException("the session is over");
        }
        ReviewItem next = scheduler.next(entry.item(), answer, now);
        List<Study.Entry> rest = Study.answered(line, entry, next, studyDay.apply(now), studyDay);
        done++;
        line = List.copyOf(rest);
        return new Study.Entry(entry.flashcardId(), next);
    }

    /**
     * The flashcards were read again (a pull): each question still in the line takes its item as
     * it is now, so the answer goes on from there. One whose flashcard or question is gone, that is
     * suspended, or that was answered elsewhere and is not due today any more leaves the line.
     */
    public void retake(List<Study.Source> sources, Instant now) {
        Map<List<String>, ReviewItem> items = new HashMap<>();
        for (Study.Source source : sources) {
            source.items().forEach(item -> items.put(List.of(source.flashcardId(), item.key()), item));
        }
        LocalDate today = studyDay.apply(now);
        List<Study.Entry> kept = new ArrayList<>();
        for (Study.Entry entry : line) {
            ReviewItem item = items.get(List.of(entry.flashcardId(), entry.item().key()));
            if (item != null && dueToday(item, today)) {
                kept.add(new Study.Entry(entry.flashcardId(), item));
            }
        }
        line = List.copyOf(kept);
    }

    private boolean dueToday(ReviewItem item, LocalDate today) {
        if (item.buried() != null && today.isBefore(item.buried())) {
            return false;
        }
        return item.phase() == Phase.NEW || item.due() == null || !studyDay.apply(item.due()).isAfter(today);
    }

    /** The questions of that flashcard leave the line, as when it is suspended. */
    public void drop(String flashcardId) {
        line = line.stream().filter(e -> !e.flashcardId().equals(flashcardId)).toList();
    }

    /** Sepultar: the current question waits until the next day of study, with its state as it was. */
    public Study.Entry bury(Instant now) {
        Study.Entry entry = current();
        if (entry == null) {
            throw new IllegalStateException("the session is over");
        }
        LocalDate tomorrow = studyDay.apply(now).plusDays(1);
        line = List.copyOf(line.subList(1, line.size()));
        return new Study.Entry(entry.flashcardId(), entry.item().buriedUntil(tomorrow));
    }
}
