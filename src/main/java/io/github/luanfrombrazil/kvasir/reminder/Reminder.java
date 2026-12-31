package io.github.luanfrombrazil.kvasir.reminder;

import io.github.luanfrombrazil.kvasir.log.Log;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A loose reminder, of no card (D-91): a VTODO with its DUE and one VALARM.
 *
 * @param notifyAt when its notice comes: at the time itself, or later after Adiar
 */
public record Reminder(String uid, String text, LocalDateTime at, LocalDateTime notifyAt, boolean done) {

    public static Reminder create(String text, LocalDateTime at) {
        return new Reminder(UUID.randomUUID().toString(), text, at, at, false);
    }

    public Reminder moved(LocalDateTime to) {
        return new Reminder(uid, text, to, to, done);
    }

    public Reminder withText(String value) {
        return new Reminder(uid, value, at, notifyAt, done);
    }

    public Reminder postponed(LocalDateTime to) {
        return new Reminder(uid, text, at, to, done);
    }

    public Reminder withDone(boolean value) {
        return new Reminder(uid, text, at, notifyAt, value);
    }

    public Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("uid", uid);
        data.put("text", text);
        data.put("at", at.toString());
        if (!notifyAt.equals(at)) {
            data.put("notifyAt", notifyAt.toString());
        }
        data.put("done", done);
        return data;
    }

    /**
     * The reminders the vault keeps, and the entries written wrong by hand (a date that cannot be
     * read): those are kept as they are, to be written back, so that the text is never lost.
     */
    public record Read(List<Reminder> reminders, List<Object> unreadable) {
    }

    public static Read read(Object data) {
        List<Reminder> reminders = new ArrayList<>();
        List<Object> unreadable = new ArrayList<>();
        if (data instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> map && map.get("uid") instanceof String uid
                        && map.get("text") instanceof String text && map.get("at") instanceof String at) {
                    LocalDateTime time = time(at);
                    if (time == null) {
                        Log.warn("Lembrete com data ilegível não lido: " + text);
                        unreadable.add(entry);
                        continue;
                    }
                    LocalDateTime later = map.get("notifyAt") instanceof String when ? time(when) : null;
                    reminders.add(new Reminder(uid, text, time, later == null ? time : later,
                            Boolean.TRUE.equals(map.get("done"))));
                }
            }
        }
        return new Read(reminders, unreadable);
    }

    private static LocalDateTime time(String text) {
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException wrong) {
            return null;
        }
    }
}
