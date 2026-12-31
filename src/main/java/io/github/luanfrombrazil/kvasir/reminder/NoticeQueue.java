package io.github.luanfrombrazil.kvasir.reminder;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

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

        private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

        private Due at(LocalDateTime when) {
            return new Due(cardId, uid, title, place, color, start, allDay, when);
        }

        /** As the vault keeps it while it waits: held for a focus block, or postponed. */
        public Map<String, Object> toData() {
            Map<String, Object> data = new LinkedHashMap<>();
            if (cardId != null) {
                data.put("card", cardId);
            }
            data.put("uid", uid);
            data.put("title", title);
            data.put("place", place);
            if (color != null) {
                data.put("color", color);
            }
            data.put("start", start.toString());
            data.put("allDay", allDay);
            data.put("at", at.toString());
            return data;
        }

        /** The other way; empty when the data is not a whole notice, which is then left out. */
        public static Optional<Due> from(Object data) {
            if (!(data instanceof Map<?, ?> map) || !(map.get("uid") instanceof String uid)
                    || !(map.get("start") instanceof String start) || !(map.get("at") instanceof String at)) {
                return Optional.empty();
            }
            // A card or a track without a name gives a notice without one, as the vault gave it.
            String title = map.get("title") instanceof String text ? text : null;
            String place = map.get("place") instanceof String text ? text : null;
            try {
                return Optional.of(new Due(map.get("card") instanceof String card ? card : null, uid, title, place,
                        map.get("color") instanceof String color && COLOR.matcher(color).matches() ? color : null,
                        LocalDateTime.parse(start), Boolean.TRUE.equals(map.get("allDay")), LocalDateTime.parse(at)));
            } catch (DateTimeParseException broken) {
                return Optional.empty();
            }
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
    /** The notices of the hours the clock went back that were taken before: they do not come again. */
    private final Set<String> taken = new HashSet<>();
    private LocalDateTime takenUpTo;

    /** @param checked up to when the notices were taken the last time, or null */
    public NoticeQueue(Source source, LocalDateTime checked, LocalDateTime now) {
        this(source, checked, List.of(), List.of(), now);
    }

    /**
     * @param checked   up to when the notices were taken the last time, or null
     * @param held      the notices of the vault then held for a focus block: they come now
     * @param postponed the notices then postponed: each comes at its time
     */
    public NoticeQueue(Source source, LocalDateTime checked, List<Due> held, List<Due> postponed, LocalDateTime now) {
        this.source = source;
        LocalDateTime oldest = now.minusHours(MISSED_HOURS);
        last = checked == null || checked.isAfter(now) ? now : checked.isBefore(oldest) ? oldest : checked;
        // As old as the notices missed while the app was closed, and no older; and one still to come
        // (the clock went back) is taken from the vault again at its time.
        held.stream().filter(due -> !due.at().isBefore(oldest) && !due.at().isAfter(now)).forEach(waiting::add);
        postponed.stream().filter(due -> !due.at().isBefore(oldest)).forEach(this.postponed::add);
    }

    /**
     * The notices to show now, in their order. A postponed one held for a focus block stays with
     * the postponed ones, so that it is kept as postponed when the app closes.
     */
    public List<Due> tick(LocalDateTime now, boolean silent) {
        if (now.isAfter(last)) {
            source.between(last, now).stream().filter(due -> !taken.remove(key(due))).forEach(waiting::add);
            last = now;
            if (takenUpTo != null && !now.isBefore(takenUpTo)) {
                taken.clear();
                takenUpTo = null;
            }
        }
        if (silent) {
            return List.of();
        }
        List<Due> back = postponed.stream().filter(due -> !due.at().isAfter(now)).toList();
        postponed.removeAll(back);
        List<Due> due = Stream.concat(waiting.stream(), back.stream()).sorted(Comparator.comparing(Due::at)).toList();
        waiting.clear();
        return due;
    }

    /** The same notice again, later. */
    public void postpone(Due due, LocalDateTime to) {
        postponed.add(due.at(to));
    }

    /**
     * The app's time zone changed. The dates keep their hours, the clock does not: when it goes
     * back, the hours between come again, and of their notices only those not taken yet come (a
     * date put there now); when it goes forward, the hours skipped come as the ones missed while
     * the app was closed. A notice postponed comes at the same moment as before, in the new zone.
     */
    public void zoneChanged(ZoneId from, ZoneId to) {
        LocalDateTime now = sameMoment(last, from, to);
        if (now.isBefore(last)) {
            source.between(now, last).forEach(due -> taken.add(key(due)));
            takenUpTo = takenUpTo == null || last.isAfter(takenUpTo) ? last : takenUpTo;
            last = now;
        }
        postponed.replaceAll(due -> due.at(sameMoment(due.at(), from, to)));
    }

    /** The time a clock in the other zone shows at the moment this one shows that time. */
    public static LocalDateTime sameMoment(LocalDateTime time, ZoneId from, ZoneId to) {
        return time.atZone(from).withZoneSameInstant(to).toLocalDateTime();
    }

    private static String key(Due due) {
        return due.uid() + "@" + due.at();
    }

    /** How many notices a focus block is holding. */
    public int held() {
        return waiting.size() + (int) postponed.stream().filter(due -> !due.at().isAfter(last)).count();
    }

    /** Up to when the notices were taken: where to go on from the next time the app opens. */
    public LocalDateTime checked() {
        return last;
    }

    /** The notices taken from the vault but held for a focus block: kept for the next time. */
    public List<Due> heldNotices() {
        return List.copyOf(waiting);
    }

    /** The notices postponed, held for a focus block or not: kept for the next time. */
    public List<Due> postponedNotices() {
        return List.copyOf(postponed);
    }
}
