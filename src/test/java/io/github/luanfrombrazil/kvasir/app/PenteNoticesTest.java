package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.reminder.NoticeQueue;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.*;

/** Pente fino dos avisos: duas semanas de relógio andando de 30 em 30 s, com datas de todo tipo. */
class PenteNoticesTest {

    @Test
    void twoWeeksOfNotices() throws Exception {
        LocalDateTime start = LocalDateTime.of(2027, 1, 25, 8, 0);
        LocalDate d0 = start.toLocalDate();
        Track track = new Track("t1", "Cálculo", "#3574f0", "calculo");
        Map<String, List<LocalDateTime>> expected = new LinkedHashMap<>();
        add(track, expected, "hora com 10 min", DateProperty.at("Prova", d0.plusDays(1), LocalTime.of(15, 0)).withAlarms(List.of(10)),
                List.of(d0.plusDays(1).atTime(14, 50)));
        add(track, expected, "dia inteiro, véspera 9h", DateProperty.onDay("Entrega", d0.plusDays(3)).withAlarms(List.of(900)),
                List.of(d0.plusDays(2).atTime(9, 0)));
        add(track, expected, "dia inteiro, no dia 9h", DateProperty.onDay("Seminário", d0.plusDays(4)).withAlarms(List.of(-540)),
                List.of(d0.plusDays(4).atTime(9, 0)));
        add(track, expected, "dois avisos", DateProperty.at("Aula", d0.plusDays(2), LocalTime.of(10, 0)).withAlarms(List.of(60, 1440)),
                List.of(d0.plusDays(1).atTime(10, 0), d0.plusDays(2).atTime(9, 0)));
        add(track, expected, "semanal 3 vezes na hora", DateProperty.at("Monitoria", d0.plusDays(1), LocalTime.of(8, 0))
                .withRecurrence("FREQ=WEEKLY;COUNT=3").withAlarms(List.of(0)),
                List.of(d0.plusDays(1).atTime(8, 0), d0.plusDays(8).atTime(8, 0)));
        add(track, expected, "diário até sexta", DateProperty.at("Revisão", d0, LocalTime.of(20, 0))
                .withRecurrence("FREQ=DAILY;UNTIL=20270129T235959Z").withAlarms(List.of(5)),
                List.of(d0.atTime(19, 55), d0.plusDays(1).atTime(19, 55), d0.plusDays(2).atTime(19, 55), d0.plusDays(3).atTime(19, 55),
                        d0.plusDays(4).atTime(19, 55)));
        add(track, expected, "já passou", DateProperty.at("Velha", d0.minusDays(3), LocalTime.of(10, 0)).withAlarms(List.of(10)), List.of());
        add(track, expected, "à meia-noite", DateProperty.at("Virada", d0.plusDays(5), LocalTime.MIDNIGHT).withAlarms(List.of(30)),
                List.of(d0.plusDays(4).atTime(23, 30)));
        DateProperty cancelled = DateProperty.at("Cancelada", d0.plusDays(1), LocalTime.of(11, 0)).withAlarms(List.of(10));
        cancelled = new DateProperty(cancelled.uid(), cancelled.name(), null, cancelled.start(), cancelled.end(), false, null, null,
                "CANCELLED", Instant.now(), 1, List.of(10));
        add(track, expected, "cancelada", cancelled, List.of());
        add(track, expected, "sem aviso", DateProperty.at("Muda", d0.plusDays(1), LocalTime.of(12, 0)), List.of());
        Method collect = DayBridge.class.getDeclaredMethod("collect", Track.class, List.class, LocalDateTime.class, LocalDateTime.class, List.class);
        collect.setAccessible(true);
        NoticeQueue.Source source = (after, upTo) -> {
            List<NoticeQueue.Due> into = new ArrayList<>();
            try {
                collect.invoke(null, track, track.cards(), after, upTo, into);
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
            return into;
        };
        List<String> report = new ArrayList<>();
        Map<String, List<LocalDateTime>> got = new LinkedHashMap<>();
        // With the app open all the time, and with it closed for a night and opened again.
        for (boolean closedAtNight : new boolean[]{false, true}) {
            got.clear();
            NoticeQueue queue = new NoticeQueue(source, null, start);
            LocalDateTime now = start;
            while (now.isBefore(start.plusDays(14))) {
                now = now.plusSeconds(30);
                if (closedAtNight && now.equals(start.plusDays(1).withHour(14).withMinute(0))) {
                    // Closed at 14:00, opened at 16:00: what passed comes when it opens.
                    LocalDateTime checked = queue.checked();
                    now = now.plusHours(2);
                    queue = new NoticeQueue(source, checked, now);
                }
                for (NoticeQueue.Due due : queue.tick(now, false)) {
                    got.computeIfAbsent(due.title(), k -> new ArrayList<>()).add(due.at());
                    if (Duration.between(due.at(), now).toMinutes() > 1 && !closedAtNight) {
                        report.add("PROBLEMA atrasado " + due.title() + " devia " + due.at() + " veio " + now);
                    }
                }
            }
            String mode = closedAtNight ? "fechado das 14h às 16h do dia 2" : "aberto o tempo todo";
            for (var e : expected.entrySet()) {
                String title = e.getKey().split("\\|")[1];
                List<LocalDateTime> came = got.getOrDefault(title, List.of());
                List<LocalDateTime> want = e.getValue();
                report.add((came.equals(want) ? "ok " : "PROBLEMA ") + mode + " | " + e.getKey().split("\\|")[0] + ": esperado " + want + ", veio " + came);
            }
        }
        report.add("texto: " + DayBridge.when(new NoticeQueue.Due("c", "u", "Prova", "Cálculo", null, start.plusMinutes(10), false,
                start), start) + " / " + DayBridge.when(new NoticeQueue.Due("c", "u", "Entrega", "Cálculo", null, start.plusDays(1), true,
                start), start));
        Files.createDirectories(Path.of("target"));
        Files.write(Path.of("target", "pente-avisos.txt"), report);
    }

    private static void add(Track track, Map<String, List<LocalDateTime>> expected, String what, DateProperty date, List<LocalDateTime> at) {
        Card card = new Card(UUID.randomUUID().toString(), date.name(), null);
        card.properties().add(date);
        track.cards().add(card);
        expected.put(what + "|" + date.name(), at);
    }
}
