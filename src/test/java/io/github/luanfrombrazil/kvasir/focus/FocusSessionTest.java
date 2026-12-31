package io.github.luanfrombrazil.kvasir.focus;

import io.github.luanfrombrazil.kvasir.focus.FocusSettings.Block;
import io.github.luanfrombrazil.kvasir.focus.FocusSettings.Kind;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FocusSessionTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 3, 14, 0);

    private LocalDateTime now = START;

    private static List<Integer> minutes(FocusSettings settings) {
        return settings.blocks().stream().map(Block::minutes).toList();
    }

    private void run(FocusSession session, int minutes) {
        for (int i = 0; i < minutes; i++) {
            now = now.plusMinutes(1);
            session.tick(now);
        }
    }

    @Test
    void theSessionIsCutIntoFocusAndBreaks() {
        FocusSettings hour = FocusSettings.DEFAULT;
        assertEquals(List.of(25, 5, 25, 5), minutes(hour));
        assertEquals(List.of(25, 25, 10), minutes(hour.withFlags(true, true, false, true, true)));
        List<Block> long4 = hour.withTotal(130).blocks();
        assertEquals(new Block(Kind.LONG_BREAK, 15), long4.getLast());
        // Without the short breaks the long one stays.
        assertTrue(hour.withTotal(130).withFlags(true, true, false, true, true).blocks().contains(new Block(Kind.LONG_BREAK, 15)));
    }

    @Test
    void breaksStartAloneAndTheNextFocusWaits() {
        FocusSession session = new FocusSession(FocusSettings.DEFAULT, START);
        assertTrue(session.focusing());
        assertEquals("Foco 1 de 2", session.title());
        run(session, 25);
        assertEquals("Pausa curta", session.title());
        assertTrue(session.running());
        assertFalse(session.focusing());
        run(session, 10);
        assertEquals("Foco 2 de 2", session.title());
        assertTrue(session.waiting());
        assertEquals(30, session.elapsedMinutes());
        session.resume(now);
        run(session, 30);
        assertTrue(session.over());
        assertEquals("1h · 2 focos · 2 pausas", session.summary());
    }

    @Test
    void theTimeAsleepDoesNotCount() {
        FocusSession session = new FocusSession(FocusSettings.DEFAULT, START);
        run(session, 3);
        now = now.plusHours(5);
        session.tick(now);
        assertEquals(3, session.elapsedMinutes());
    }

    @Test
    void theAnswersKeepTheirQuestion() throws Exception {
        Map<String, Map<String, Object>> files = new HashMap<>();
        FocusStore store = new FocusStore(new FocusStore.Files() {
            @Override
            public Map<String, Object> read(String name) {
                return files.getOrDefault(name, Map.of());
            }

            @Override
            public void save(String name, Map<String, Object> data) {
                files.put(name, data);
            }
        });
        FocusSettings settings = FocusSettings.DEFAULT.withTotal(90)
                .withQuestions(List.of(new FocusQuestion("Onde?", FocusQuestion.Type.OPTIONS, List.of("Casa", "Biblioteca"))));
        store.save(settings);
        assertEquals(settings, store.settings());
        FocusSession session = new FocusSession(settings, START);
        run(session, 12);
        store.save(session, List.of());
        store.save(session, List.of(new FocusStore.Answer(settings.questions().getFirst(), "Casa")));
        List<?> sessions = (List<?>) files.get("focus/sessions/2026-12").get("sessions");
        assertEquals(1, sessions.size());
        Map<?, ?> answer = (Map<?, ?>) ((List<?>) ((Map<?, ?>) sessions.getFirst()).get("answers")).getFirst();
        assertEquals("Onde?", answer.get("text"));
        assertEquals("Casa", answer.get("answer"));
    }
}
