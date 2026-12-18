package io.github.luanfrombrazil.kvasir.focus;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The choices of the Foco, kept for the next sessions. The times are in minutes.
 *
 * @param total      how long a session lasts
 * @param longEvery  after how many focus blocks the long break comes
 * @param autoBreaks whether a break starts by itself, and {@code autoFocus} the same for the focus after it
 */
public record FocusSettings(int total, int focus, int shortBreak, int longBreak, int longEvery, boolean skipShort,
                            boolean autoBreaks, boolean autoFocus, boolean questionnaire, boolean sound,
                            List<FocusQuestion> questions) {

    /** Four turns of the clock. */
    public static final int MAX_TOTAL = 240;

    public static final FocusSettings DEFAULT = new FocusSettings(60, 25, 5, 15, 4, false, true, false, true, true,
            FocusQuestion.DEFAULTS);

    public FocusSettings {
        total = Math.clamp(total, 5, MAX_TOTAL);
        focus = Math.clamp(focus, 1, 120);
        shortBreak = Math.clamp(shortBreak, 1, 60);
        longBreak = Math.clamp(longBreak, 1, 60);
        longEvery = Math.clamp(longEvery, 1, 12);
        questions = List.copyOf(questions);
    }

    public enum Kind { FOCUS, SHORT_BREAK, LONG_BREAK }

    /** A stretch of the session, in minutes. */
    public record Block(Kind kind, int minutes) {
        public boolean focus() {
            return kind == Kind.FOCUS;
        }
    }

    /** The session cut into focus and breaks; the last block takes what is left. */
    public List<Block> blocks() {
        List<Block> blocks = new ArrayList<>();
        int left = total;
        for (int done = 1; left > 0; done++) {
            left = add(blocks, Kind.FOCUS, focus, left);
            if (done % longEvery == 0) {
                left = add(blocks, Kind.LONG_BREAK, longBreak, left);
            } else if (!skipShort) {
                left = add(blocks, Kind.SHORT_BREAK, shortBreak, left);
            }
        }
        return blocks;
    }

    private static int add(List<Block> blocks, Kind kind, int minutes, int left) {
        int length = Math.min(minutes, left);
        if (length > 0) {
            blocks.add(new Block(kind, length));
        }
        return left - length;
    }

    public Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", total);
        data.put("focus", focus);
        data.put("shortBreak", shortBreak);
        data.put("longBreak", longBreak);
        data.put("longEvery", longEvery);
        data.put("skipShort", skipShort);
        data.put("autoBreaks", autoBreaks);
        data.put("autoFocus", autoFocus);
        data.put("questionnaire", questionnaire);
        data.put("sound", sound);
        data.put("questions", questions.stream().map(FocusQuestion::toData).toList());
        return data;
    }

    public static FocusSettings of(Map<String, Object> data) {
        FocusSettings d = DEFAULT;
        return new FocusSettings(number(data, "total", d.total), number(data, "focus", d.focus),
                number(data, "shortBreak", d.shortBreak), number(data, "longBreak", d.longBreak),
                number(data, "longEvery", d.longEvery), flag(data, "skipShort", d.skipShort),
                flag(data, "autoBreaks", d.autoBreaks), flag(data, "autoFocus", d.autoFocus),
                flag(data, "questionnaire", d.questionnaire), flag(data, "sound", d.sound),
                FocusQuestion.listFrom(data.get("questions")));
    }

    private static int number(Map<String, Object> data, String key, int fallback) {
        return data.get(key) instanceof Number n ? n.intValue() : fallback;
    }

    private static boolean flag(Map<String, Object> data, String key, boolean fallback) {
        return data.get(key) instanceof Boolean b ? b : fallback;
    }

    public FocusSettings withTotal(int value) {
        return new FocusSettings(value, focus, shortBreak, longBreak, longEvery, skipShort, autoBreaks, autoFocus,
                questionnaire, sound, questions);
    }

    public FocusSettings withTimes(int newFocus, int newShort, int newLong, int newEvery) {
        return new FocusSettings(total, newFocus, newShort, newLong, newEvery, skipShort, autoBreaks, autoFocus,
                questionnaire, sound, questions);
    }

    public FocusSettings withFlags(boolean newSkip, boolean newBreaks, boolean newFocus, boolean newAsk, boolean newSound) {
        return new FocusSettings(total, focus, shortBreak, longBreak, longEvery, newSkip, newBreaks, newFocus, newAsk,
                newSound, questions);
    }

    public FocusSettings withQuestions(List<FocusQuestion> value) {
        return new FocusSettings(total, focus, shortBreak, longBreak, longEvery, skipShort, autoBreaks, autoFocus,
                questionnaire, sound, value);
    }
}
