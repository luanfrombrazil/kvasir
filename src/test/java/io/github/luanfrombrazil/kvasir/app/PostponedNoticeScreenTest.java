package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarSettings;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * On screen: a notice postponed and the app closed comes back once, at its time, when the app opens
 * again; the notices already seen do not come again. Only runs with:
 * mvn test -Dcapture=true -Dtest=PostponedNoticeScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class PostponedNoticeScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path root;

    private MainView view;

    @Test
    void aPostponedNoticeComesBackAfterTheAppOpensAgain() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            Card card = setup.createCard("Cálculo II", null);
            // Its notice came five minutes ago, while the app was closed.
            LocalDateTime start = CalendarSettings.now().plusMinutes(5).truncatedTo(ChronoUnit.MINUTES);
            setup.addDate(card, DateProperty.at("Prova 1", start.toLocalDate(), start.toLocalTime()).withAlarms(List.of(10)));
            vault.saveData("reminders", Map.of("checked", start.minusMinutes(15).toString()));

            Hands.play(() -> view = new MainView(vault), 1440, 900, CSS, hands -> {
                hands.pause(30);
                hands.then(() -> view.tick(CalendarSettings.now()));
                hands.pause(10);
                hands.check(() -> hands.shows("Adiar 10 min"), () -> "the notice missed did not come");
                hands.capture("adiado-aviso.png");
                hands.click(() -> hands.find("Adiar 10 min"));
                hands.pause(10);
                hands.check(() -> view.day().board().getChildren().isEmpty(), () -> "the notice did not go away");
                hands.then(PostponedNoticeScreenTest.this::close);
            });

            Hands.play(() -> view = new MainView(vault), 1440, 900, CSS, hands -> {
                hands.pause(30);
                hands.then(() -> view.tick(CalendarSettings.now()));
                hands.pause(10);
                hands.check(() -> view.day().board().getChildren().isEmpty(), () -> "a notice already seen came again");
                hands.then(() -> view.tick(CalendarSettings.now().plusMinutes(11)));
                hands.pause(10);
                hands.check(() -> view.day().board().getChildren().size() == 1, () -> "the postponed notice did not come");
                hands.check(() -> hands.shows("Prova 1"), () -> "the notice that came is not the date's");
                hands.capture("adiado-volta.png");
                hands.click(() -> hands.find("Fechar aviso"));
                hands.then(() -> view.tick(CalendarSettings.now().plusMinutes(12)));
                hands.pause(10);
                hands.check(() -> view.day().board().getChildren().isEmpty(), () -> "the postponed notice came twice");
                hands.then(PostponedNoticeScreenTest.this::close);
            });
        }
    }

    private void close() {
        try {
            view.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
