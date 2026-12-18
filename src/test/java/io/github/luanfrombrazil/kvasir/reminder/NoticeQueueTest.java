package io.github.luanfrombrazil.kvasir.reminder;

import io.github.luanfrombrazil.kvasir.property.AlarmText;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.reminder.NoticeQueue.Due;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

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
    void theFocusHoldsItUntilTheBreak() {
        NoticeQueue queue = new NoticeQueue(source, null, AT.minusMinutes(1));
        assertEquals(List.of(), queue.tick(AT.plusMinutes(1), true));
        assertEquals(1, queue.held());
        // Closed like this, the notice comes the next time the app opens.
        assertEquals(List.of(CALL), new NoticeQueue(source, queue.checked(), AT.plusHours(2)).tick(AT.plusHours(2), false));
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
}
