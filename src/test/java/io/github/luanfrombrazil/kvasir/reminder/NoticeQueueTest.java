package io.github.luanfrombrazil.kvasir.reminder;

import io.github.luanfrombrazil.kvasir.property.AlarmText;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.reminder.NoticeQueue.Due;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NoticeQueueTest {

    private static final LocalDateTime AT = LocalDateTime.of(2026, 12, 3, 15, 0);
    private static final Due CALL = new Due(null, "r", "Ligar pro banco", "Lembrete", null, AT, false, AT);

    private final NoticeQueue.Source source = (after, upTo) ->
            AT.isAfter(after) && !AT.isAfter(upTo) ? List.of(CALL) : List.of();

    @Test
    void aNoticeComesOnceAndAgainWhenPostponed() {
        NoticeQueue queue = new NoticeQueue(source, null, AT.minusMinutes(1));
        assertEquals(List.of(), queue.tick(AT.minusSeconds(1), false));
        assertEquals(List.of(CALL), queue.tick(AT, false));
        assertEquals(List.of(), queue.tick(AT.plusSeconds(1), false));
        queue.postpone(CALL, AT.plusMinutes(10));
        assertEquals(List.of(), queue.tick(AT.plusMinutes(9), false));
        assertEquals(1, queue.tick(AT.plusMinutes(10), false).size());
    }

    @Test
    void theZoneGoingBackThreeHoursBringsEachNoticeOnce() {
        // The dates keep their hours: what the clock shows changes, not them.
        LocalDateTime seen = AT.minusHours(1);
        List<LocalDateTime> dates = new ArrayList<>(List.of(seen));
        NoticeQueue.Source wall = (after, upTo) -> dates.stream()
                .filter(at -> at.isAfter(after) && !at.isAfter(upTo))
                .map(at -> new Due(null, at.toString(), "Aviso", "Lembrete", null, at, false, at)).toList();
        NoticeQueue queue = new NoticeQueue(wall, AT.minusHours(2), AT.minusHours(2));
        assertEquals(1, queue.tick(AT, false).size(), "the one of 14:00");

        queue.zoneChanged(ZoneOffset.UTC, ZoneOffset.ofHours(-3));
        LocalDateTime now = AT.minusHours(3);
        LocalDateTime put = now.plusMinutes(30);
        dates.add(put);
        assertEquals(List.of(), queue.tick(now, false));
        List<Due> due = queue.tick(put, false);
        assertEquals(1, due.size(), "a date put in the three hours the clock went back did not come");
        assertEquals(put, due.getFirst().at());
        assertEquals(List.of(), queue.tick(seen, false), "the one of 14:00 came again");
        assertEquals(List.of(), queue.tick(AT.plusHours(4), false));
    }

    @Test
    void theZoneGoingForwardBringsTheSkippedHoursAsMissed() {
        LocalDateTime skipped = AT.plusHours(1);
        NoticeQueue.Source wall = (after, upTo) -> skipped.isAfter(after) && !skipped.isAfter(upTo)
                ? List.of(new Due(null, "d", "Aviso", "Lembrete", null, skipped, false, skipped)) : List.of();
        NoticeQueue queue = new NoticeQueue(wall, AT, AT);
        queue.tick(AT, false);
        queue.zoneChanged(ZoneOffset.ofHours(-3), ZoneOffset.UTC);
        assertEquals(1, queue.tick(AT.plusHours(3), false).size(), "the date of the hours skipped never came");
        assertEquals(List.of(), queue.tick(AT.plusHours(4), false));
    }

    @Test
    void aPostponedNoticeKeepsItsMomentWhenTheZoneChanges() {
        NoticeQueue queue = new NoticeQueue(source, null, AT.minusMinutes(1));
        queue.tick(AT, false);
        queue.postpone(CALL, AT.plusMinutes(10));
        queue.zoneChanged(ZoneOffset.UTC, ZoneOffset.ofHours(-3));
        assertEquals(List.of(), queue.tick(AT.minusHours(3).plusMinutes(9), false));
        assertEquals(1, queue.tick(AT.minusHours(3).plusMinutes(10), false).size());
    }

    @Test
    void theFocusHoldsItUntilTheBreak() {
        NoticeQueue queue = new NoticeQueue(source, null, AT.minusMinutes(1));
        assertEquals(List.of(), queue.tick(AT.plusMinutes(1), true));
        assertEquals(1, queue.held());
        // Closed like this, the notice comes the next time the app opens.
        assertEquals(List.of(CALL), reopened(queue, AT.plusHours(2)).tick(AT.plusHours(2), false));
        assertEquals(List.of(CALL), queue.tick(AT.plusMinutes(20), false));
        assertEquals(0, queue.held());
    }

    @Test
    void theAlarmsFollowTheDateAndReadWell() {
        DateProperty date = DateProperty.at("Prova", LocalDate.of(2026, 12, 3), LocalTime.of(15, 0)).withAlarms(List.of(1440, 10));
        assertEquals(List.of(10, 1440), date.alarms());
        assertEquals(List.of(10, 1440), date.movedTo(LocalDate.of(2026, 12, 9)).alarms());
        DateProperty allDay = date.withTime(null);
        assertEquals(List.of("1 dia antes às 09:00"), allDay.alarms().stream().map(m -> AlarmText.describe(m, true)).toList());
        assertEquals(List.of(1440), allDay.withTime(LocalTime.NOON).alarms());
        assertEquals("No dia às 09:00", AlarmText.describe(-540, true));
        assertEquals("10 min antes", AlarmText.describe(10, false));
        assertEquals("1 h antes", AlarmText.describe(60, false));
        assertEquals("Na hora", AlarmText.describe(0, false));
    }

    /** Closes the app and opens it again at "then", with what the queue kept. */
    private static NoticeQueue reopened(NoticeQueue queue, NoticeQueue.Source source, LocalDateTime then) {
        return new NoticeQueue(source, queue.checked(), stored(queue.heldNotices()), stored(queue.postponedNotices()), then);
    }

    private NoticeQueue reopened(NoticeQueue queue, LocalDateTime then) {
        return reopened(queue, source, then);
    }

    /** As written to the vault and read back. */
    private static List<Due> stored(List<Due> notices) {
        return notices.stream().map(Due::toData).map(Due::from).map(Optional::orElseThrow).toList();
    }

    @Test
    void aNoticePostponedTwiceSurvivesTheAppClosing() {
        NoticeQueue queue = new NoticeQueue(source, null, AT.minusMinutes(1));
        assertEquals(List.of(CALL), queue.tick(AT, false));
        queue.postpone(CALL, AT.plusMinutes(10));
        Due again = queue.tick(AT.plusMinutes(10), false).getFirst();
        queue.postpone(again, AT.plusMinutes(30));
        NoticeQueue next = reopened(queue, AT.plusMinutes(15));
        assertEquals(List.of(), next.tick(AT.plusMinutes(20), false), "not before its time");
        List<Due> came = next.tick(AT.plusMinutes(30), false);
        assertEquals(1, came.size(), "the notice postponed twice was lost");
        assertEquals("Ligar pro banco", came.getFirst().title());
    }

    @Test
    void aPostponedNoticeComesBackAloneAndAtItsTime() {
        LocalDateTime other = AT.plusMinutes(5);
        Due meeting = new Due(null, "m", "Reunião", "Lembrete", null, other, false, other);
        NoticeQueue.Source two = (after, upTo) -> Stream.of(CALL, meeting)
                .filter(due -> due.at().isAfter(after) && !due.at().isAfter(upTo)).toList();
        NoticeQueue queue = new NoticeQueue(two, null, AT.minusMinutes(1));
        assertEquals(List.of(CALL), queue.tick(AT, false));
        queue.postpone(CALL, AT.plusHours(1));
        // The other one came and was seen.
        assertEquals(List.of(meeting), queue.tick(other, false));
        NoticeQueue next = reopened(queue, two, AT.plusMinutes(10));
        assertEquals(List.of(), next.tick(AT.plusMinutes(10), false), "notices already seen came again");
        assertEquals(1, next.tick(AT.plusHours(1), false).size(), "the postponed one at its time");
    }

    @Test
    void aNoticeHeldByTheFocusSurvivesTheAppClosing() {
        NoticeQueue queue = new NoticeQueue(source, null, AT.minusMinutes(1));
        assertEquals(List.of(), queue.tick(AT, true));
        NoticeQueue next = reopened(queue, AT.plusHours(3));
        assertEquals(List.of(CALL), next.tick(AT.plusHours(3), false));
        assertEquals(List.of(), next.tick(AT.plusHours(3).plusSeconds(1), false), "only once");
    }

    @Test
    void aBrokenKeptNoticeIsLeftOut() {
        assertEquals(Optional.empty(), Due.from(Map.of("uid", "r", "at", "ontem")));
        assertEquals(Optional.empty(), Due.from("texto"));
        Map<String, Object> noStart = new LinkedHashMap<>(CALL.toData());
        noStart.remove("start");
        assertEquals(Optional.empty(), Due.from(noStart), "a notice without its start cannot be shown");
        Map<String, Object> badColor = new LinkedHashMap<>(CALL.toData());
        badColor.put("color", "vermelho");
        assertEquals(Optional.of(CALL), Due.from(badColor), "a color that cannot be read is left out");
        assertEquals(Optional.of(CALL), Due.from(CALL.toData()));
        Due untitled = new Due("c", "d", null, null, null, AT, false, AT);
        assertEquals(Optional.of(untitled), Due.from(untitled.toData()), "a card or a track without a name loses its notice");
    }

    @Test
    void aKeptNoticeOlderThanTheMissedOnesIsLeftOut() {
        NoticeQueue queue = new NoticeQueue(source, null, AT.minusMinutes(1));
        assertEquals(List.of(), queue.tick(AT, true));
        // Opened a week later: what was missed goes back a day, and so do the kept notices.
        assertEquals(List.of(), reopened(queue, AT.plusDays(7)).tick(AT.plusDays(7), false));
    }

    @Test
    void aHeldNoticeComesOnceWhenTheClockGoesBack() {
        NoticeQueue queue = new NoticeQueue(source, null, AT.minusMinutes(1));
        assertEquals(List.of(), queue.tick(AT.plusMinutes(10), true));
        // Closed at 15:10 and opened at 14:20 (the hour went back, or another time zone).
        NoticeQueue next = reopened(queue, AT.minusMinutes(40));
        assertEquals(List.of(), next.tick(AT.minusMinutes(40), false), "the kept copy and then the vault's");
        assertEquals(List.of(CALL), next.tick(AT, false), "at its time again");
    }

    @Test
    void aNoticeCreatedAfterTheClockWentBackComes() {
        Due meeting = new Due(null, "m", "Reunião", "Lembrete", null, AT.minusMinutes(20), false, AT.minusMinutes(20));
        NoticeQueue.Source later = (after, upTo) -> meeting.at().isAfter(after) && !meeting.at().isAfter(upTo)
                ? List.of(meeting) : List.of();
        NoticeQueue next = new NoticeQueue(later, AT.plusMinutes(10), List.of(), List.of(), AT.minusMinutes(40));
        assertEquals(List.of(meeting), next.tick(AT.minusMinutes(20), false));
    }

    @Test
    void aPostponedNoticeHeldByTheFocusStaysPostponed() {
        NoticeQueue queue = new NoticeQueue(source, null, AT.minusMinutes(1));
        Due again = queue.tick(AT, false).getFirst();
        queue.postpone(again, AT.plusMinutes(5));
        assertEquals(List.of(), queue.tick(AT.plusMinutes(5), true));
        assertEquals(1, queue.held());
        assertEquals(List.of(), queue.heldNotices());
        assertEquals(1, queue.postponedNotices().size(), "kept as postponed when the app closes");
        assertEquals(1, reopened(queue, AT.plusMinutes(8)).tick(AT.plusMinutes(8), false).size());
        assertEquals(1, queue.tick(AT.plusMinutes(6), false).size(), "at the break");
        assertEquals(0, queue.held());
    }

    @Test
    void aNoticeTakenInTheLastSecondIsNotTakenAgain() {
        LocalDateTime notifyAt = AT.plusNanos(345_000_000);
        Due late = new Due(null, "r", "Ligar pro banco", "Lembrete", null, AT, false, notifyAt);
        NoticeQueue.Source postponed = (after, upTo) ->
                notifyAt.isAfter(after) && !notifyAt.isAfter(upTo) ? List.of(late) : List.of();
        NoticeQueue queue = new NoticeQueue(postponed, null, AT.minusMinutes(1));
        assertEquals(List.of(), queue.tick(AT.plusNanos(900_000_000), true));
        NoticeQueue next = reopened(queue, postponed, AT.plusMinutes(5));
        assertEquals(List.of(late), next.tick(AT.plusMinutes(5), false));
    }
}
