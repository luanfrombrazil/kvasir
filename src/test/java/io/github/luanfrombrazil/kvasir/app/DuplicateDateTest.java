package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Duplicar data on the calendar (N-6): the copy is the same date, of a card of any level, with a
 * uid of its own. Only runs with: mvn test -Dcapture=true -Dtest=DuplicateDateTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class DuplicateDateTest {

    @TempDir
    Path root;

    @Test
    void theCopyIsTheSameDateOfACardInsideAModulo() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            Card module = setup.createCard("Derivadas", null, LevelEditor.NEW_SHAPE + "container");
            setup.open(module);
            Card inside = setup.createCard("Prova", null);
            DateProperty date = DateProperty.at("Prova 1", LocalDate.of(2027, 1, 8), LocalTime.of(14, 0))
                    .withEnd(LocalTime.of(16, 0)).withRecurrence("FREQ=WEEKLY;BYDAY=FR").withAlarms(List.of(30));
            setup.addDate(inside, date);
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
                    MainView view = new MainView(vault);
                    new Scene(view, 1200, 800);
                    view.openTrack(track);
                    view.calendar.duplicateDate(inside.id(), date.uid());
                    List<DateProperty> dates = view.locate(inside.id()).orElseThrow().card().properties().stream()
                            .filter(DateProperty.class::isInstance).map(DateProperty.class::cast).toList();
                    check(dates.size() == 2, "the date of a card inside a Módulo was not duplicated: " + dates);
                    DateProperty copy = dates.get(1);
                    check(!copy.uid().equals(date.uid()), "the copy has the same uid");
                    check(List.of(date.name(), date.start(), date.end(), date.recurrence(), date.alarms())
                            .equals(List.of(copy.name(), copy.start(), copy.end(), copy.recurrence(), copy.alarms())),
                            "the copy lost part of the date: " + copy);
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
