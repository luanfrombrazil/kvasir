package io.github.luanfrombrazil.secondbrain.flashcard;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Writes a {@link ReviewItem} to the data of a file and reads it back. */
public final class ReviewItems {

    private ReviewItems() {
    }

    /** Whether there is anything to keep: a new item never buried is the same as none. */
    public static boolean worthKeeping(ReviewItem item) {
        return item.phase() != Phase.NEW || item.buried() != null;
    }

    public static Map<String, Object> toData(ReviewItem item) {
        Map<String, Object> i = new LinkedHashMap<>();
        i.put("phase", item.phase().key());
        if (item.due() != null) {
            i.put("due", item.due().toString());
        }
        i.put("interval", item.interval());
        if (item.step() > 0) {
            i.put("step", item.step());
        }
        i.put("ease", item.ease());
        if (item.stability() > 0) {
            i.put("stability", item.stability());
            i.put("difficulty", item.difficulty());
        }
        i.put("reviews", item.reviews());
        i.put("lapses", item.lapses());
        if (item.buried() != null) {
            i.put("buried", item.buried().toString());
        }
        if (item.last() != null) {
            i.put("last", item.last().toString());
        }
        return i;
    }

    public static ReviewItem fromData(String key, Map<?, ?> i) {
        return new ReviewItem(key, Phase.fromKey(i.get("phase")), instant(i.get("due")), number(i.get("interval")),
                (int) number(i.get("step")), i.get("ease") == null ? ReviewItem.START_EASE : number(i.get("ease")),
                number(i.get("stability")), number(i.get("difficulty")), (int) number(i.get("reviews")),
                (int) number(i.get("lapses")), day(i.get("buried")), instant(i.get("last")));
    }

    public static double number(Object value) {
        return value instanceof Number n ? n.doubleValue() : 0;
    }

    public static Instant instant(Object value) {
        try {
            return value == null ? null : Instant.parse(value.toString());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static LocalDate day(Object value) {
        try {
            return value == null ? null : LocalDate.parse(value.toString());
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
