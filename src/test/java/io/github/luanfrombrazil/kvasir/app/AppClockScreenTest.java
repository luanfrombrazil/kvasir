package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarSettings;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.scene.Node;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * On screen: with the calendar on a zone that is on another day than the system, a date of the
 * app's today shows as Hoje in the Início (R-8). Only runs with:
 * mvn test -Dcapture=true -Dtest=AppClockScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class AppClockScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path root;

    private MainView view;

    @Test
    void aDateOfTheAppsTodayIsHoje() throws Exception {
        // One of the two is always on another day than the system.
        ZoneId app = Stream.of("Etc/GMT+12", "Pacific/Kiritimati").map(ZoneId::of)
                .filter(zone -> !LocalDate.now(zone).equals(LocalDate.now())).findFirst().orElseThrow();
        CalendarSettings before = CalendarSettings.current();
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = vault.createCard(track, null, "Prova 1");
            card.properties().add(DateProperty.at("Prova", LocalDate.now(app), LocalTime.of(23, 0)));
            vault.saveCard(track, card, null);
            Hands.play(() -> view = new MainView(vault), 1440, 900, CSS, hands -> {
                // After the window read its settings, as Configurações › Calendário changes it.
                hands.then(() -> {
                    CalendarSettings.set(CalendarSettings.current().withClock(true, app.getId()));
                    view.refreshHome();
                });
                hands.pause(30);
                hands.capture("inicio-no-fuso-do-app.png");
                hands.check(() -> labels(view).anyMatch(text -> text.startsWith("Hoje 23")),
                        () -> "the date of the app's today is not Hoje");
            });
        } finally {
            CalendarSettings.set(before);
        }
    }

    private static Stream<String> labels(Node root) {
        return root.lookupAll(".label").stream().filter(Label.class::isInstance)
                .map(node -> ((Label) node).getText()).filter(Objects::nonNull);
    }
}
