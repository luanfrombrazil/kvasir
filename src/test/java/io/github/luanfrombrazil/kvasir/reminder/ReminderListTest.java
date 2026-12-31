package io.github.luanfrombrazil.kvasir.reminder;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A reminder written wrong by hand leaves out only itself (N-4): the vault opens, the others stay. */
class ReminderListTest {

    @Test
    void aWrongDateLeavesOutOnlyItsReminder() {
        List<Reminder> read = Reminder.read(List.of(
                Map.of("uid", "a", "text", "Ligar pro banco", "at", "2026-12-31T09:00"),
                Map.of("uid", "b", "text", "Data errada", "at", "31/12/2026 09:00"),
                Map.of("uid", "c", "text", "Adiado errado", "at", "2026-12-31T10:00", "notifyAt", "amanhã"))).reminders();
        assertEquals(List.of("a", "c"), read.stream().map(Reminder::uid).toList());
        assertEquals(LocalDateTime.of(2026, 12, 31, 10, 0), read.get(1).notifyAt(), "a wrong Adiar comes at its time");
    }

    @Test
    void theOneWrittenWrongIsKeptAsItIs() {
        Map<String, Object> wrong = Map.of("uid", "b", "text", "Data errada", "at", "31/12/2026 09:00");
        Reminder.Read read = Reminder.read(List.of(Map.of("uid", "a", "text", "Ligar", "at", "2026-12-31T09:00"), wrong));
        assertEquals(List.of(wrong), read.unreadable(), "its text would be lost when the reminders are written");
    }
}
