package io.github.luanfrombrazil.kvasir.flashcard;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Configurações › Flashcards: the scheduler (FSRS, the default, or SM-2), the retention FSRS
 * aims at and the limits of a day.
 */
public record FlashcardSettings(String scheduler, double retention, int newPerDay, int reviewsPerDay) {

    public static final String FSRS = "fsrs";
    public static final String SM2 = "sm2";
    public static final FlashcardSettings DEFAULT = new FlashcardSettings(FSRS, 0.9, 20, 200);

    public FlashcardSettings {
        scheduler = SM2.equals(scheduler) ? SM2 : FSRS;
        retention = Math.max(0.7, Math.min(0.99, retention));
        newPerDay = Math.max(0, Math.min(9999, newPerDay));
        reviewsPerDay = Math.max(0, Math.min(9999, reviewsPerDay));
    }

    public Scheduler schedulerInUse() {
        return Scheduler.of(scheduler, retention);
    }

    public FlashcardSettings withScheduler(String value) {
        return new FlashcardSettings(value, retention, newPerDay, reviewsPerDay);
    }

    public FlashcardSettings withRetention(double value) {
        return new FlashcardSettings(scheduler, value, newPerDay, reviewsPerDay);
    }

    public FlashcardSettings withNewPerDay(int value) {
        return new FlashcardSettings(scheduler, retention, value, reviewsPerDay);
    }

    public FlashcardSettings withReviewsPerDay(int value) {
        return new FlashcardSettings(scheduler, retention, newPerDay, value);
    }

    public Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("scheduler", scheduler);
        data.put("retention", retention);
        data.put("newPerDay", newPerDay);
        data.put("reviewsPerDay", reviewsPerDay);
        return data;
    }

    public static FlashcardSettings fromData(Object value) {
        if (!(value instanceof Map<?, ?> data)) {
            return DEFAULT;
        }
        return new FlashcardSettings(String.valueOf(data.get("scheduler")),
                data.get("retention") instanceof Number n ? n.doubleValue() : DEFAULT.retention(),
                data.get("newPerDay") instanceof Number n ? n.intValue() : DEFAULT.newPerDay(),
                data.get("reviewsPerDay") instanceof Number n ? n.intValue() : DEFAULT.reviewsPerDay());
    }
}
