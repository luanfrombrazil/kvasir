package io.github.luanfrombrazil.kvasir.desk;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Configurações › Notificações: whether the notices of the dates and reminders come, how, and the
 * sound of each thing (a notice, a break of the Foco, a focus block); an empty sound is the
 * system's beep. One for the whole app.
 *
 * @param enabled       whether the notices come at all
 * @param system        whether a notification of the system comes too, while the window is not in use
 * @param holdInFocus   whether the notices wait for the break while a focus block goes on
 * @param postpone      the minutes of Adiar
 * @param closeAfter    the seconds a notice stays in the corner; 0 until it is closed
 * @param noticeSound   whether a notice makes its sound
 * @param volume        from 0 to 100
 */
public record NoticeSettings(boolean enabled, boolean system, boolean holdInFocus, int postpone, int closeAfter,
                             boolean noticeSound, String noticeFile, String breakFile, String focusFile, int volume) {

    /** The things that make a sound. */
    public enum Sound { NOTICE, BREAK, FOCUS }

    public static final NoticeSettings DEFAULT = new NoticeSettings(true, true, true, 10, 0, false, "", "", "", 80);

    private static volatile NoticeSettings current = DEFAULT;

    public NoticeSettings {
        postpone = Math.clamp(postpone, 1, 24 * 60);
        closeAfter = Math.clamp(closeAfter, 0, 600);
        noticeFile = noticeFile == null ? "" : noticeFile;
        breakFile = breakFile == null ? "" : breakFile;
        focusFile = focusFile == null ? "" : focusFile;
        volume = Math.clamp(volume, 0, 100);
    }

    public static NoticeSettings current() {
        return current;
    }

    public static void set(NoticeSettings settings) {
        current = settings == null ? DEFAULT : settings;
    }

    /** The file of that sound, or empty for the beep. */
    public String file(Sound sound) {
        return switch (sound) {
            case NOTICE -> noticeFile;
            case BREAK -> breakFile;
            case FOCUS -> focusFile;
        };
    }

    public NoticeSettings withFile(Sound sound, String file) {
        return new NoticeSettings(enabled, system, holdInFocus, postpone, closeAfter, noticeSound,
                sound == Sound.NOTICE ? file : noticeFile, sound == Sound.BREAK ? file : breakFile,
                sound == Sound.FOCUS ? file : focusFile, volume);
    }

    public NoticeSettings withFlags(boolean on, boolean ofSystem, boolean hold, boolean sound) {
        return new NoticeSettings(on, ofSystem, hold, postpone, closeAfter, sound, noticeFile, breakFile, focusFile,
                volume);
    }

    public NoticeSettings withTimes(int postponeMinutes, int closeSeconds) {
        return new NoticeSettings(enabled, system, holdInFocus, postponeMinutes, closeSeconds, noticeSound, noticeFile,
                breakFile, focusFile, volume);
    }

    public NoticeSettings withVolume(int value) {
        return new NoticeSettings(enabled, system, holdInFocus, postpone, closeAfter, noticeSound, noticeFile,
                breakFile, focusFile, value);
    }

    public Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("enabled", enabled);
        data.put("system", system);
        data.put("holdInFocus", holdInFocus);
        data.put("postpone", postpone);
        data.put("closeAfter", closeAfter);
        data.put("noticeSound", noticeSound);
        data.put("noticeFile", noticeFile);
        data.put("breakFile", breakFile);
        data.put("focusFile", focusFile);
        data.put("volume", volume);
        return data;
    }

    public static NoticeSettings fromData(Object value) {
        if (!(value instanceof Map<?, ?> data)) {
            return DEFAULT;
        }
        NoticeSettings d = DEFAULT;
        return new NoticeSettings(flag(data, "enabled", d.enabled), flag(data, "system", d.system),
                flag(data, "holdInFocus", d.holdInFocus), number(data, "postpone", d.postpone),
                number(data, "closeAfter", d.closeAfter), flag(data, "noticeSound", d.noticeSound),
                text(data, "noticeFile"), text(data, "breakFile"), text(data, "focusFile"),
                number(data, "volume", d.volume));
    }

    private static String text(Map<?, ?> data, String key) {
        return data.get(key) instanceof String s ? s : "";
    }

    private static int number(Map<?, ?> data, String key, int fallback) {
        return data.get(key) instanceof Number n ? n.intValue() : fallback;
    }

    private static boolean flag(Map<?, ?> data, String key, boolean fallback) {
        return data.get(key) instanceof Boolean b ? b : fallback;
    }
}
