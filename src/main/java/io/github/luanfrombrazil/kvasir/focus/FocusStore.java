package io.github.luanfrombrazil.kvasir.focus;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Where the Foco keeps its settings and its sessions, one file per month. */
public final class FocusStore {

    /** The plain data files of the vault, by name. */
    public interface Files {
        Map<String, Object> read(String name) throws IOException;

        void save(String name, Map<String, Object> data) throws IOException;
    }

    /** The answer with the question as it was then, so a later edit does not change the past. */
    public record Answer(FocusQuestion question, Object value) {
    }

    private static final String SETTINGS = "focus/settings";

    private final Files files;

    public FocusStore(Files files) {
        this.files = files;
    }

    public FocusSettings settings() throws IOException {
        return FocusSettings.of(files.read(SETTINGS));
    }

    public void save(FocusSettings settings) throws IOException {
        files.save(SETTINGS, settings.toData());
    }

    /** Writes the session, or writes it again with its answers. */
    public void save(FocusSession session, List<Answer> answers) throws IOException {
        Map<String, Object> entry = session.toData();
        if (!answers.isEmpty()) {
            entry.put("answers", answers.stream().map(answer -> {
                Map<String, Object> data = answer.question().toData();
                data.put("answer", answer.value());
                return data;
            }).toList());
        }
        LocalDateTime start = session.start();
        String name = "focus/sessions/%d-%02d".formatted(start.getYear(), start.getMonthValue());
        Map<String, Object> data = new LinkedHashMap<>(files.read(name));
        List<Object> sessions = new ArrayList<>(data.get("sessions") instanceof List<?> list ? list : List.of());
        sessions.removeIf(old -> old instanceof Map<?, ?> map && entry.get("start").equals(map.get("start")));
        sessions.add(entry);
        data.put("sessions", sessions);
        files.save(name, data);
    }
}
