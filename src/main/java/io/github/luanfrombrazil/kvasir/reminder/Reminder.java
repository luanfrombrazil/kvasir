package io.github.luanfrombrazil.kvasir.reminder;

import java.time.LocalDateTime;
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

    public static List<Reminder> listFrom(Object data) {
        List<Reminder> reminders = new ArrayList<>();
        if (data instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> map && map.get("uid") instanceof String uid
                        && map.get("text") instanceof String text && map.get("at") instanceof String at) {
                    LocalDateTime time = LocalDateTime.parse(at);
                    reminders.add(new Reminder(uid, text, time, map.get("notifyAt") instanceof String later
                            ? LocalDateTime.parse(later) : time, Boolean.TRUE.equals(map.get("done"))));
                }
            }
        }
        return reminders;
    }
}
