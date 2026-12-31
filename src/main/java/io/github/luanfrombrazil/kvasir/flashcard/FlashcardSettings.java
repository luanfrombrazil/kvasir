package io.github.luanfrombrazil.kvasir.flashcard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Configurações › Flashcards: the scheduler (FSRS, the default, or SM-2), the retention FSRS aims
 * at, the limits of a day, the short steps, the intervals, the order of the line, when the day
 * turns, what a card forgotten too often becomes, and how the review answers.
 *
 * @param learningSteps   the short steps of a new card, in minutes
 * @param relearningSteps the short steps after a lapse, in minutes
 * @param graduatingDays  the first interval after the steps with Bom (SM-2)
 * @param easyDays        the first interval with Fácil (SM-2)
 * @param maxDays         no interval goes past this
 * @param newOrder        the new cards {@link #AFTER} the reviews, {@link #BEFORE} them, or {@link #MIXED}
 * @param shuffle         whether the reviews and the new cards come shuffled instead of by due time
 * @param dayStartHour    the hour the day of study turns, such as 4 for four in the morning
 * @param leechLapses     after this many lapses a card is a leech; 0 never
 * @param leechAction     a leech is {@link #MARK}ed or {@link #SUSPEND}ed
 * @param showWaits       whether the answer buttons show when the card comes back
 * @param numberKeys      whether 1 to 4 answer
 * @param spaceGood       whether Espaço and Enter answer Bom once the answer is shown
 */
public record FlashcardSettings(String scheduler, double retention, int newPerDay, int reviewsPerDay,
                                List<Integer> learningSteps, List<Integer> relearningSteps, int graduatingDays,
                                int easyDays, int maxDays, String newOrder, boolean shuffle, int dayStartHour,
                                int leechLapses, String leechAction, boolean showWaits, boolean numberKeys,
                                boolean spaceGood) {

    public static final String FSRS = "fsrs";
    public static final String SM2 = "sm2";
    public static final String AFTER = "after";
    public static final String BEFORE = "before";
    public static final String MIXED = "mixed";
    public static final String MARK = "mark";
    public static final String SUSPEND = "suspend";
    public static final int MAX_DAYS = 36500;

    public static final FlashcardSettings DEFAULT = new FlashcardSettings(FSRS, 0.9, 20, 200, List.of(1, 10),
            List.of(10), 1, 4, MAX_DAYS, AFTER, false, 0, 8, MARK, true, true, true);

    public FlashcardSettings {
        scheduler = SM2.equals(scheduler) ? SM2 : FSRS;
        retention = Math.max(0.7, Math.min(0.99, retention));
        newPerDay = Math.max(0, Math.min(9999, newPerDay));
        reviewsPerDay = Math.max(0, Math.min(9999, reviewsPerDay));
        learningSteps = steps(learningSteps, List.of(1, 10));
        relearningSteps = steps(relearningSteps, List.of(10));
        maxDays = Math.clamp(maxDays, 1, MAX_DAYS);
        graduatingDays = Math.clamp(graduatingDays, 1, maxDays);
        easyDays = Math.clamp(easyDays, graduatingDays, Math.max(graduatingDays, maxDays));
        newOrder = BEFORE.equals(newOrder) || MIXED.equals(newOrder) ? newOrder : AFTER;
        dayStartHour = Math.clamp(dayStartHour, 0, 23);
        leechLapses = Math.clamp(leechLapses, 0, 99);
        leechAction = SUSPEND.equals(leechAction) ? SUSPEND : MARK;
    }

    private static List<Integer> steps(List<Integer> steps, List<Integer> fallback) {
        List<Integer> kept = steps == null ? List.of() : steps.stream().filter(s -> s != null && s > 0)
                .map(s -> Math.min(s, 60 * 24 * 7)).toList();
        return kept.isEmpty() ? fallback : List.copyOf(kept);
    }

    public Scheduler schedulerInUse() {
        java.time.Duration[] learning = learningSteps.stream().map(java.time.Duration::ofMinutes)
                .toArray(java.time.Duration[]::new);
        java.time.Duration[] relearning = relearningSteps.stream().map(java.time.Duration::ofMinutes)
                .toArray(java.time.Duration[]::new);
        return SM2.equals(scheduler) ? new Sm2(learning, relearning, maxDays, graduatingDays, easyDays)
                : new Fsrs(retention, learning, relearning, maxDays);
    }

    /** The day of study of that moment: before {@link #dayStartHour} it is still yesterday's. */
    public java.time.LocalDate studyDay(java.time.Instant now, java.time.ZoneId zone) {
        return now.atZone(zone).minusHours(dayStartHour).toLocalDate();
    }

    /** "1m 10m", "1h", "2d": how the steps are written in Configurações. */
    public static String writeSteps(List<Integer> minutes) {
        List<String> parts = new ArrayList<>();
        for (int m : minutes) {
            parts.add(m % (60 * 24) == 0 ? m / (60 * 24) + "d" : m % 60 == 0 ? m / 60 + "h" : m + "m");
        }
        return String.join(" ", parts);
    }

    /** Reads "1m 10m 1h 1d" (a number alone is minutes); null when something is not a step. */
    public static List<Integer> readSteps(String text) {
        List<Integer> steps = new ArrayList<>();
        for (String part : text.strip().toLowerCase(Locale.ROOT).split("[\\s,;]+")) {
            if (part.isEmpty()) {
                continue;
            }
            char last = part.charAt(part.length() - 1);
            int unit = switch (last) {
                case 'h' -> 60;
                case 'd' -> 60 * 24;
                case 'm' -> 1;
                default -> Character.isDigit(last) ? 1 : -1;
            };
            if (unit < 0) {
                return null;
            }
            String number = Character.isDigit(part.charAt(part.length() - 1)) ? part : part.substring(0, part.length() - 1);
            try {
                int value = Integer.parseInt(number);
                if (value <= 0) {
                    return null;
                }
                steps.add(value * unit);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return steps.isEmpty() ? null : steps;
    }

    public FlashcardSettings withScheduler(String value) {
        return new FlashcardSettings(value, retention, newPerDay, reviewsPerDay, learningSteps, relearningSteps,
                graduatingDays, easyDays, maxDays, newOrder, shuffle, dayStartHour, leechLapses, leechAction, showWaits,
                numberKeys, spaceGood);
    }

    public FlashcardSettings withRetention(double value) {
        return new FlashcardSettings(scheduler, value, newPerDay, reviewsPerDay, learningSteps, relearningSteps,
                graduatingDays, easyDays, maxDays, newOrder, shuffle, dayStartHour, leechLapses, leechAction, showWaits,
                numberKeys, spaceGood);
    }

    public FlashcardSettings withNewPerDay(int value) {
        return new FlashcardSettings(scheduler, retention, value, reviewsPerDay, learningSteps, relearningSteps,
                graduatingDays, easyDays, maxDays, newOrder, shuffle, dayStartHour, leechLapses, leechAction, showWaits,
                numberKeys, spaceGood);
    }

    public FlashcardSettings withReviewsPerDay(int value) {
        return new FlashcardSettings(scheduler, retention, newPerDay, value, learningSteps, relearningSteps,
                graduatingDays, easyDays, maxDays, newOrder, shuffle, dayStartHour, leechLapses, leechAction, showWaits,
                numberKeys, spaceGood);
    }

    public FlashcardSettings withSteps(List<Integer> learning, List<Integer> relearning) {
        return new FlashcardSettings(scheduler, retention, newPerDay, reviewsPerDay, learning, relearning,
                graduatingDays, easyDays, maxDays, newOrder, shuffle, dayStartHour, leechLapses, leechAction, showWaits,
                numberKeys, spaceGood);
    }

    public FlashcardSettings withIntervals(int graduating, int easy, int max) {
        return new FlashcardSettings(scheduler, retention, newPerDay, reviewsPerDay, learningSteps, relearningSteps,
                graduating, easy, max, newOrder, shuffle, dayStartHour, leechLapses, leechAction, showWaits,
                numberKeys, spaceGood);
    }

    public FlashcardSettings withOrder(String order, boolean shuffled) {
        return new FlashcardSettings(scheduler, retention, newPerDay, reviewsPerDay, learningSteps, relearningSteps,
                graduatingDays, easyDays, maxDays, order, shuffled, dayStartHour, leechLapses, leechAction, showWaits,
                numberKeys, spaceGood);
    }

    public FlashcardSettings withDayStartHour(int hour) {
        return new FlashcardSettings(scheduler, retention, newPerDay, reviewsPerDay, learningSteps, relearningSteps,
                graduatingDays, easyDays, maxDays, newOrder, shuffle, hour, leechLapses, leechAction, showWaits,
                numberKeys, spaceGood);
    }

    public FlashcardSettings withLeech(int lapses, String action) {
        return new FlashcardSettings(scheduler, retention, newPerDay, reviewsPerDay, learningSteps, relearningSteps,
                graduatingDays, easyDays, maxDays, newOrder, shuffle, dayStartHour, lapses, action, showWaits,
                numberKeys, spaceGood);
    }

    public FlashcardSettings withReview(boolean waits, boolean numbers, boolean space) {
        return new FlashcardSettings(scheduler, retention, newPerDay, reviewsPerDay, learningSteps, relearningSteps,
                graduatingDays, easyDays, maxDays, newOrder, shuffle, dayStartHour, leechLapses, leechAction, waits,
                numbers, space);
    }

    /** Whether a card with that many lapses has just become a leech. */
    public boolean leech(int lapses) {
        return leechLapses > 0 && lapses >= leechLapses;
    }

    public Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("scheduler", scheduler);
        data.put("retention", retention);
        data.put("newPerDay", newPerDay);
        data.put("reviewsPerDay", reviewsPerDay);
        data.put("learningSteps", learningSteps);
        data.put("relearningSteps", relearningSteps);
        data.put("graduatingDays", graduatingDays);
        data.put("easyDays", easyDays);
        data.put("maxDays", maxDays);
        data.put("newOrder", newOrder);
        data.put("shuffle", shuffle);
        data.put("dayStartHour", dayStartHour);
        data.put("leechLapses", leechLapses);
        data.put("leechAction", leechAction);
        data.put("showWaits", showWaits);
        data.put("numberKeys", numberKeys);
        data.put("spaceGood", spaceGood);
        return data;
    }

    public static FlashcardSettings fromData(Object value) {
        if (!(value instanceof Map<?, ?> data)) {
            return DEFAULT;
        }
        FlashcardSettings d = DEFAULT;
        return new FlashcardSettings(String.valueOf(data.get("scheduler")),
                data.get("retention") instanceof Number n ? n.doubleValue() : d.retention(),
                number(data, "newPerDay", d.newPerDay()), number(data, "reviewsPerDay", d.reviewsPerDay()),
                list(data.get("learningSteps"), d.learningSteps()), list(data.get("relearningSteps"), d.relearningSteps()),
                number(data, "graduatingDays", d.graduatingDays()), number(data, "easyDays", d.easyDays()),
                number(data, "maxDays", d.maxDays()), String.valueOf(data.get("newOrder")),
                flag(data, "shuffle", d.shuffle()), number(data, "dayStartHour", d.dayStartHour()),
                number(data, "leechLapses", d.leechLapses()), String.valueOf(data.get("leechAction")),
                flag(data, "showWaits", d.showWaits()), flag(data, "numberKeys", d.numberKeys()),
                flag(data, "spaceGood", d.spaceGood()));
    }

    private static int number(Map<?, ?> data, String key, int fallback) {
        return data.get(key) instanceof Number n ? n.intValue() : fallback;
    }

    private static boolean flag(Map<?, ?> data, String key, boolean fallback) {
        return data.get(key) instanceof Boolean b ? b : fallback;
    }

    private static List<Integer> list(Object value, List<Integer> fallback) {
        if (!(value instanceof List<?> items)) {
            return fallback;
        }
        return items.stream().filter(Number.class::isInstance).map(n -> ((Number) n).intValue()).toList();
    }
}
