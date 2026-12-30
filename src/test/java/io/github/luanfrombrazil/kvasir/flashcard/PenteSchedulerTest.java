package io.github.luanfrombrazil.kvasir.flashcard;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

/** Pente fino da repetição espaçada: um ano de estudo simulado, dia a dia, nos dois agendadores. */
class PenteSchedulerTest {

    private final List<String> report = new ArrayList<>();

    @Test
    void aYearOfStudyInEveryScheduler() throws Exception {
        Map<String, Scheduler> schedulers = new LinkedHashMap<>();
        schedulers.put("FSRS 0,90", new Fsrs(0.9));
        schedulers.put("FSRS 0,80", new Fsrs(0.8));
        schedulers.put("FSRS 0,97", new Fsrs(0.97));
        schedulers.put("SM-2", new Sm2());
        for (var entry : schedulers.entrySet()) {
            String name = entry.getKey();
            Scheduler s = entry.getValue();
            alwaysGood(name, s);
            order(name, s);
            year(name, s, new Random(1), 0.85);
            year(name, s, new Random(2), 0.5);
            year(name, s, new Random(3), 0.98);
        }
        // How the waits are written.
        for (Duration d : List.of(Duration.ofSeconds(10), Duration.ofMinutes(59), Duration.ofMinutes(61), Duration.ofHours(23),
                Duration.ofDays(1), Duration.ofDays(30), Duration.ofDays(31), Duration.ofDays(364), Duration.ofDays(365),
                Duration.ofDays(548), Duration.ofDays(36500))) {
            report.add("describe " + d + " -> " + Scheduler.describe(d));
        }
        Files.createDirectories(Path.of("target"));
        Files.write(Path.of("target", "pente-flashcards.txt"), report);
        List<String> problems = report.stream().filter(l -> l.startsWith("PROBLEMA")).toList();
        if (!problems.isEmpty()) {
            throw new AssertionError(String.join("\n", problems));
        }
    }

    /** Bom every time it is due: the waits only grow, and reach months. */
    private void alwaysGood(String name, Scheduler s) {
        Instant now = Instant.parse("2027-01-01T12:00:00Z");
        ReviewItem item = ReviewItem.fresh("front");
        List<String> waits = new ArrayList<>();
        double last = -1;
        for (int i = 0; i < 15; i++) {
            ReviewItem next = s.next(item, Answer.GOOD, now);
            check(name + " sempre Bom " + i, item, next, now);
            Duration wait = Duration.between(now, next.due());
            waits.add(Scheduler.describe(wait));
            if (next.phase() == Phase.REVIEW && wait.toMinutes() < last) {
                report.add("PROBLEMA " + name + ": sempre Bom, o intervalo encolheu em " + i + ": " + waits);
            }
            if (next.phase() == Phase.REVIEW) {
                last = wait.toMinutes();
            }
            now = next.due();
            item = next;
        }
        report.add(name + " sempre Bom: " + waits);
    }

    /** At any point, De novo ≤ Difícil ≤ Bom ≤ Fácil. */
    private void order(String name, Scheduler s) {
        Instant now = Instant.parse("2027-01-01T12:00:00Z");
        ReviewItem item = ReviewItem.fresh("front");
        for (int i = 0; i < 12; i++) {
            long[] w = new long[4];
            for (Answer a : Answer.values()) {
                w[a.ordinal()] = s.wait(item, a, now).toSeconds();
            }
            for (int k = 0; k < 3; k++) {
                if (w[k] > w[k + 1]) {
                    report.add(String.format("PROBLEMA %s: %s espera mais que %s (fase %s, revisão %d): %s", name,
                            Answer.values()[k].label(), Answer.values()[k + 1].label(), item.phase(), i, Arrays.toString(w)));
                }
            }
            ReviewItem next = s.next(item, i % 4 == 3 ? Answer.HARD : Answer.GOOD, now);
            now = next.due();
            item = next;
        }
    }

    /** 200 cards studied each day for a year; each answer right with that chance. */
    private void year(String name, Scheduler s, Random random, double right) {
        Instant start = Instant.parse("2027-01-01T09:00:00Z");
        List<ReviewItem> items = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            items.add(ReviewItem.fresh("c" + i));
        }
        int answers = 0;
        int maxDue = 0;
        for (int day = 0; day < 365; day++) {
            Instant morning = start.plus(Duration.ofDays(day));
            LocalDate today = LocalDate.ofInstant(morning, ZoneOffset.UTC);
            Instant now = morning;
            // A session: all that is due, the short steps again in the same session.
            for (int round = 0; round < 6; round++) {
                for (int i = 0; i < items.size(); i++) {
                    ReviewItem item = items.get(i);
                    if (!item.dueAt(now, today)) {
                        continue;
                    }
                    double roll = random.nextDouble();
                    Answer answer = roll < right ? (roll < right * 0.15 ? Answer.EASY : roll < right * 0.3 ? Answer.HARD : Answer.GOOD) : Answer.AGAIN;
                    ReviewItem next = s.next(item, answer, now);
                    check(name + " dia " + day, item, next, now);
                    items.set(i, next);
                    answers++;
                    now = now.plusSeconds(20);
                }
                now = now.plus(Duration.ofMinutes(11));
            }
            int due = 0;
            for (ReviewItem item : items) {
                if (item.dueAt(morning.plus(Duration.ofDays(1)), today.plusDays(1))) {
                    due++;
                }
            }
            maxDue = Math.max(maxDue, due);
        }
        Map<Phase, Integer> phases = new EnumMap<>(Phase.class);
        double maxInterval = 0;
        int lapses = 0;
        for (ReviewItem item : items) {
            phases.merge(item.phase(), 1, Integer::sum);
            maxInterval = Math.max(maxInterval, item.interval());
            lapses += item.lapses();
        }
        report.add(String.format("%s ano com %.0f%% certas: %d respostas, até %d por dia, fases %s, maior intervalo %.0f dias, %d lapsos",
                name, right * 100, answers, maxDue, phases, maxInterval, lapses));
    }

    private void check(String where, ReviewItem before, ReviewItem after, Instant now) {
        if (after.due() == null || !after.due().isAfter(now)) {
            report.add("PROBLEMA " + where + ": próxima vez não está no futuro: " + after);
        }
        if (Double.isNaN(after.interval()) || after.interval() < 0 || after.interval() > 36500.5) {
            report.add("PROBLEMA " + where + ": intervalo " + after.interval());
        }
        if (Double.isNaN(after.stability()) || Double.isNaN(after.difficulty()) || Double.isNaN(after.ease())) {
            report.add("PROBLEMA " + where + ": NaN " + after);
        }
        if (after.difficulty() != 0 && (after.difficulty() < 1 || after.difficulty() > 10)) {
            report.add("PROBLEMA " + where + ": dificuldade fora de 1..10 " + after.difficulty());
        }
        if (after.ease() < 1.3 - 1e-9) {
            report.add("PROBLEMA " + where + ": ease abaixo de 1,3: " + after.ease());
        }
        if (after.reviews() < before.reviews() || after.lapses() < before.lapses()) {
            report.add("PROBLEMA " + where + ": contagem voltou: " + before + " -> " + after);
        }
        if (after.phase() == Phase.REVIEW && Math.abs(Duration.between(now, after.due()).toHours() / 24.0 - after.interval()) > 1.01) {
            report.add("PROBLEMA " + where + ": intervalo " + after.interval() + " e próxima vez " + after.due() + " não batem");
        }
    }
}
