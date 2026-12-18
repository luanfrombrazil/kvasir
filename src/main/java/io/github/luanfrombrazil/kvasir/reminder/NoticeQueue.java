package io.github.luanfrombrazil.kvasir.reminder;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Which notices come now. During a focus block they wait for the break. */
public final class NoticeQueue {

    /** The notices of what was missed while the app was closed go back this far. */
    private static final int MISSED_HOURS = 24;

    /**
     * A notice to show.
     *
     * @param cardId the card of the date, or null for a loose reminder
     * @param uid    the date, or the reminder
     * @param place  where it comes from: the card's title, or "Lembrete"
     * @param color  of the card's track, as "#rrggbb", or null
     * @param start  when the date starts
     * @param at     when the notice comes
     */
    public record Due(String cardId, String uid, String title, String place, String color, LocalDateTime start,
                      boolean allDay, LocalDateTime at) {

        private Due at(LocalDateTime when) {
            return new Due(cardId, uid, title, place, color, start, allDay, when);
        }
    }

    public interface Source {
        /** The notices after one moment, up to another. */
        List<Due> between(LocalDateTime after, LocalDateTime upTo);
    }

    private final Source source;
    private final List<Due> waiting = new ArrayList<>();
    private final List<Due> postponed = new ArrayList<>();
    private LocalDateTime last;

    /** @param checked up to when the notices were shown the last time, or null */
    public NoticeQueue(Source source, LocalDateTime checked, LocalDateTime now) {
        this.source = source;
        LocalDateTime oldest = now.minusHours(MISSED_HOURS);
        last = checked == null || checked.isAfter(now) ? now : checked.isBefore(oldest) ? oldest : checked;
    }

    /** The notices to show now, in their order. */
    public List<Due> tick(LocalDateTime now, boolean silent) {
        if (now.isAfter(last)) {
            waiting.addAll(source.between(last, now));
            last = now;
        }
        postponed.removeIf(due -> !due.at().isAfter(now) && waiting.add(due));
        if (silent) {
            return List.of();
        }
        List<Due> due = waiting.stream().sorted(Comparator.comparing(Due::at)).toList();
        waiting.clear();
        return due;
    }

    /** The same notice again, later. */
    public void postpone(Due due, LocalDateTime to) {
        postponed.add(due.at(to));
    }

    public int held() {
        return waiting.size();
    }

    /** Where to go on from the next time the app opens; what was still held comes again. */
    public LocalDateTime checked() {
        return waiting.stream().map(Due::at).min(Comparator.naturalOrder())
                .map(first -> first.minusSeconds(1)).orElse(last);
    }
}
