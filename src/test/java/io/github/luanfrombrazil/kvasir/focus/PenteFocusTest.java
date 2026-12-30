package io.github.luanfrombrazil.kvasir.focus;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.*;

/** Pente fino do Foco: toda duração e todo jeito de cortar, com o relógio andando segundo a segundo até o fim. */
class PenteFocusTest {

    @Test
    void everySessionRunsToTheEnd() throws Exception {
        List<String> report = new ArrayList<>();
        Map<String, Integer> tails = new TreeMap<>();
        int sessions = 0;
        for (int total = 5; total <= FocusSettings.MAX_TOTAL; total += 5) {
            for (int focus : new int[]{1, 15, 25, 50, 90, 120}) {
                for (int shortBreak : new int[]{1, 5, 10}) {
                    for (int longEvery : new int[]{1, 2, 4}) {
                        for (boolean skip : new boolean[]{false, true}) {
                            FocusSettings s = new FocusSettings(total, focus, shortBreak, 15, longEvery, skip, true, true, false, false, List.of());
                            List<FocusSettings.Block> blocks = s.blocks();
                            int sum = blocks.stream().mapToInt(FocusSettings.Block::minutes).sum();
                            if (sum != total) {
                                report.add("PROBLEMA soma " + sum + " ≠ " + total + " " + s);
                            }
                            FocusSettings.Block last = blocks.getLast();
                            if (blocks.size() > 1 && last.focus() && last.minutes() < Math.min(5, focus)) {
                                tails.merge("foco de " + last.minutes() + " min no fim", 1, Integer::sum);
                            }
                            if (blocks.size() > 1 && !last.focus()) {
                                tails.merge("termina numa pausa", 1, Integer::sum);
                            }
                            // The clock: every 1 to 90 seconds, sometimes a pause, once a sleep.
                            Random r = new Random(total * 31L + focus);
                            LocalDateTime now = LocalDateTime.of(2027, 1, 1, 8, 0);
                            FocusSession session = new FocusSession(s, now);
                            long guard = 0;
                            boolean slept = false;
                            while (!session.over() && guard++ < 2_000_000) {
                                now = now.plusSeconds(1 + r.nextInt(90));
                                if (!slept && r.nextInt(500) == 0) {
                                    now = now.plusMinutes(30);
                                    slept = true;
                                }
                                session.tick(now);
                                if (session.progress() < 0 || session.progress() > 1 || session.left().isNegative()) {
                                    report.add("PROBLEMA progresso " + session.progress() + " resta " + session.left() + " " + s);
                                    break;
                                }
                                if (session.waiting()) {
                                    session.resume(now);
                                }
                            }
                            if (!session.over()) {
                                report.add("PROBLEMA não terminou " + s);
                            } else if (Math.abs(session.elapsedMinutes() - total) > 1e-6) {
                                report.add("PROBLEMA tempo " + session.elapsedMinutes() + " de " + total);
                            }
                            String summary = session.summary();
                            if (summary.isBlank() || !session.worthKeeping()) {
                                report.add("PROBLEMA resumo vazio " + s);
                            }
                            sessions++;
                        }
                    }
                }
            }
        }
        // Pausing stops the clock; the time asleep does not count.
        FocusSession paused = new FocusSession(FocusSettings.DEFAULT, LocalDateTime.of(2027, 1, 1, 8, 0));
        paused.tick(LocalDateTime.of(2027, 1, 1, 8, 1));
        paused.pause();
        paused.tick(LocalDateTime.of(2027, 1, 1, 9, 0));
        paused.resume(LocalDateTime.of(2027, 1, 1, 9, 0));
        paused.tick(LocalDateTime.of(2027, 1, 1, 9, 1));
        report.add("pausa de 59 min: passou " + paused.elapsedMinutes() + " min (esperado 2)");
        FocusSession jump = new FocusSession(FocusSettings.DEFAULT, LocalDateTime.of(2027, 1, 1, 8, 0));
        jump.tick(LocalDateTime.of(2027, 1, 1, 8, 2, 30));
        report.add("salto de 2min30s (computador travado ou dormindo): passou " + jump.elapsedMinutes() + " min");
        FocusSession back = new FocusSession(FocusSettings.DEFAULT, LocalDateTime.of(2027, 1, 1, 8, 0));
        back.tick(LocalDateTime.of(2027, 1, 1, 7, 0));
        back.tick(LocalDateTime.of(2027, 1, 1, 7, 1));
        report.add("relógio do sistema voltou 1 h: passou " + back.elapsedMinutes() + " min");
        report.add("sessões rodadas: " + sessions);
        tails.forEach((k, v) -> report.add("cortes: " + k + " em " + v + " configurações"));
        Files.createDirectories(Path.of("target"));
        Files.write(Path.of("target", "pente-foco.txt"), report);
    }
}
