package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.scene.Node;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * A session from its menu to its questionnaire, the notices that wait for the break, the inbox and the
 * Diário. Only runs with: mvn test -Dcapture=true -Dtest=FocusMouseTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class FocusMouseTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path root;

    private MainView view;
    private LocalDateTime now;

    @Test
    void aDayWithTheFocusTheRemindersAndTheInbox() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Engenharia de Computação");
            LevelEditor setup = new LevelEditor(vault, track);
            Card card = setup.createCard("Cálculo II", null);
            LocalDateTime soon = LocalDateTime.now().plusMinutes(20);
            setup.addDate(card, DateProperty.at("Prova 1", soon.toLocalDate(), soon.toLocalTime().withSecond(0).withNano(0))
                    .withAlarms(List.of(10)));
            Hands.play(() -> view = new MainView(vault), 1440, 900, CSS, hands -> script(hands, vault, track));
            String month = "%d-%02d".formatted(LocalDate.now().getYear(), LocalDate.now().getMonthValue());
            String sessions = Files.readString(root.resolve(".kvasir/focus/sessions/" + month + ".yaml"));
            if (!sessions.contains("Produtividade") || !sessions.contains("answer: 4")) {
                throw new AssertionError(sessions);
            }
            if (!Files.exists(root.resolve("diario/" + LocalDate.now() + ".tex"))) {
                throw new AssertionError("no note in the Diário");
            }
        }
    }

    private void script(Hands hands, Vault vault, Track track) {
        hands.pause(30);
        hands.click(() -> hands.find("Foco"));
        hands.pause(20);
        hands.capture("fase11-foco.png");
        hands.click(() -> hands.find("Opções avançadas"));
        hands.pause(10);
        hands.capture("fase11-avancado.png");
        hands.click(() -> hands.find("Mais minutos"));
        hands.check(() -> hands.shows("65"), () -> "the session did not grow");
        hands.click(() -> hands.find("Menos minutos"));
        hands.click(() -> hands.find("Fechar opções avançadas"));
        hands.click(() -> hands.find("Iniciar foco"));
        hands.then(() -> now = LocalDateTime.now());
        hands.then(() -> pass(18));
        hands.check(() -> view.day().board().getChildren().isEmpty(), () -> "the notice did not wait");
        hands.check(() -> hands.shows("1 aviso na pausa"), () -> "nothing says a notice waits");
        hands.capture("fase11-sessao.png");
        hands.then(() -> pass(8));
        hands.pause(10);
        hands.check(() -> hands.shows("Adiar 10 min"), () -> "the notice did not come in the break");
        hands.capture("fase11-pausa.png");
        hands.click(() -> hands.find("Encerrar"));
        hands.pause(10);
        hands.click(() -> hands.find("Produtividade 4"));
        hands.click(() -> hands.find("Perdeu o foco? Poucas vezes"));
        hands.click(() -> hands.find("Energia 3"));
        hands.capture("fase11-questionario.png");
        hands.click(() -> hands.find("Salvar"));
        hands.pause(10);
        hands.click(() -> hands.find("Fechar aviso"));
        // The inbox.
        hands.then(() -> view.day().openCapture("A derivada direcional é o produto escalar do gradiente pelo vetor "
                + "unitário da direção.", view.getScene().getStylesheets()));
        hands.pause(20);
        hands.capture("fase11-captura.png");
        hands.then(() -> {
            Node text = view.day().captureBox().stage().getScene().lookup(".capture-text");
            text.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED, "", "",
                    javafx.scene.input.KeyCode.ENTER, false, false, false, false));
        });
        hands.pause(20);
        hands.check(() -> vault.inbox().cards().size() == 1, () -> "nothing in the inbox");
        hands.check(() -> hands.shows("Caixa de entrada"), () -> "the explorer has no inbox");
        hands.capture("fase11-caixa.png");
        hands.click(() -> hands.find("Abrir"));
        hands.pause(40);
        hands.capture("fase11-card-da-caixa.png");
        hands.then(() -> view.explorerPane.moveCardToTrack(vault.inbox().cards().getFirst().id(), track));
        hands.check(() -> track.cards().size() == 2 && vault.inbox().cards().isEmpty(), () -> "the card stayed in the inbox");
        // A loose reminder in the calendar, and the note of the day.
        hands.then(() -> view.calendar.createReminder("Ligar pro banco", LocalDate.now(), LocalTime.of(15, 0)));
        hands.then(() -> view.showCalendar());
        hands.pause(20);
        hands.check(() -> hands.shows("15:00 Ligar pro banco"), () -> "the reminder is not in the calendar");
        hands.capture("fase11-calendario.png");
        hands.click(() -> hands.find("15:00 Ligar pro banco"), 2, javafx.scene.input.MouseButton.PRIMARY);
        hands.pause(10);
        hands.check(() -> hands.shows("Concluir"), () -> "the reminder did not open");
        hands.capture("fase11-lembrete.png");
        hands.click(() -> hands.find("Concluir"));
        hands.pause(10);
        hands.check(() -> hands.shows("✓ 15:00 Ligar pro banco"), () -> "the reminder is not done");
        hands.click(() -> hands.find("Hoje"));
        hands.pause(60);
        hands.capture("fase11-diario.png");
        hands.then(() -> view.openCard(track.cards().getFirst().id()));
        hands.pause(20);
        hands.click(() -> hands.find("Prova 1"));
        hands.pause(20);
        hands.check(() -> hands.shows("10 min antes"), () -> "the date does not show its notice");
        hands.capture("fase11-aviso-da-data.png");
    }

    /** Lets minutes go by as the clock of the app would, one tick at a time. */
    private void pass(int minutes) {
        for (int i = 0; i < minutes * 2; i++) {
            now = now.plusSeconds(30);
            view.tick(now);
        }
    }
}
