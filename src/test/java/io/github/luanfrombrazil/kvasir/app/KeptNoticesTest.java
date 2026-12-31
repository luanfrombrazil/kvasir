package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.reminder.NoticeQueue.Due;
import io.github.luanfrombrazil.kvasir.reminder.Reminder;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The notices kept when the app closed (held for a focus block or postponed) come back only while
 * they still say what the vault says: a card deleted, a date cancelled, moved or without that
 * alarm, a reminder done or moved meanwhile drops them. No window opens.
 */
class KeptNoticesTest {

    @TempDir
    Path root;

    @Test
    void onlyTheNoticesStillDueAreKept() throws Exception {
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        LocalDateTime start = now.plusMinutes(5);
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = vault.createCard(track, null, "Prova 1");
            DateProperty date = DateProperty.at("Prova", start.toLocalDate(), start.toLocalTime()).withAlarms(List.of(10));
            card.properties().add(date);
            DateProperty cancelled = new DateProperty("cancelada", "Seminário", null, date.start().plusHours(1),
                    null, false, null, null, "CANCELLED", Instant.now(), 1, List.of(10));
            card.properties().add(cancelled);
            vault.saveCard(track, card, null);
            // A date written by hand without its uid gets a new one each time the vault opens.
            Card handWritten = vault.createCard(track, null, "Lista 2");
            handWritten.properties().add(DateProperty.at("Prova", start.toLocalDate(), start.toLocalTime()).withAlarms(List.of(10)));
            vault.saveCard(track, handWritten, null);
            Due ofNoUid = new Due(handWritten.id(), "outro-uid", "Prova", "Lista 2", null, start, false, start.minusMinutes(10));
            Reminder call = new Reminder("r1", "Ligar pro banco", now.minusMinutes(2), now.minusMinutes(2), false);
            Reminder later = new Reminder("r2", "Pagar a conta", now.minusMinutes(2), now.plusMinutes(20), false);

            Due held = new Due(card.id(), date.uid(), "Prova", "Prova 1", null, start, false, start.minusMinutes(10));
            Due postponed = new Due(card.id(), date.uid(), "Prova", "Prova 1", null, start, false, now.plusMinutes(30));
            Due ofReminder = new Due(null, "r1", "Ligar pro banco", "Lembrete", null, now.minusMinutes(2), false, now.minusMinutes(2));
            List<Map<String, Object>> heldGone = List.of(
                    new Due("apagado", date.uid(), "Velha", "Sumiu", null, start, false, start.minusMinutes(10)).toData(),
                    new Due(card.id(), "cancelada", "Seminário", "Prova 1", null, start.plusHours(1), false,
                            start.plusMinutes(50)).toData(),
                    new Due(null, "r-sumiu", "Ligar", "Lembrete", null, now, false, now.minusMinutes(5)).toData(),
                    // The date moved to another day, and the alarm 40 min before no longer exists.
                    new Due(card.id(), date.uid(), "Prova", "Prova 1", null, start.plusDays(3), false, start.minusMinutes(10)).toData(),
                    new Due(card.id(), date.uid(), "Prova", "Prova 1", null, start, false, start.minusMinutes(40)).toData(),
                    // The reminder was postponed on another computer: it comes at its new time.
                    new Due(null, "r2", "Pagar a conta", "Lembrete", null, now.minusMinutes(2), false, now.minusMinutes(2)).toData(),
                    Map.of("uid", "sem-inicio", "title", "x", "place", "y", "at", now.toString()));
            Map<String, Object> saved = new LinkedHashMap<>();
            saved.put("checked", now.minusMinutes(1).toString());
            saved.put("reminders", List.of(call.toData(), later.toData()));
            saved.put("held", Stream.concat(Stream.of(held.toData(), ofReminder.toData(), ofNoUid.toData()), heldGone.stream())
                    .toList());
            // A postponed reminder is not kept as a notice: Adiar moves the reminder itself.
            saved.put("postponed", List.of(postponed.toData(), ofReminder.toData()));
            vault.saveData("reminders", saved);

            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.setImplicitExit(false);
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    DayBridge day = new DayBridge(vault, host(), now);
                    day.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(30, TimeUnit.SECONDS);
            Map<String, Object> kept = vault.readData("reminders");
            assertEquals(List.of(held, ofReminder, ofNoUid), notices(kept.get("held")));
            assertEquals(List.of(postponed), notices(kept.get("postponed")));
        }
    }

    private static List<Due> notices(Object data) {
        return ((List<?>) data).stream().map(Due::from).map(Optional::orElseThrow).toList();
    }

    private static DayBridge.Host host() {
        return new DayBridge.Host() {
            @Override
            public void ring(double progress, Color color) {
            }

            @Override
            public void dialog(Parent box) {
            }

            @Override
            public void showWindow() {
            }

            @Override
            public boolean windowFocused() {
                return true;
            }

            @Override
            public void openCard(String id) {
            }

            @Override
            public void moveCard(String id, Track to) {
            }

            @Override
            public void changed() {
            }

            @Override
            public void failed(IOException error) {
                throw new UncheckedIOException(error);
            }
        };
    }
}
