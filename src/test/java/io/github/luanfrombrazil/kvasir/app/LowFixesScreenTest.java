package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.reminder.NoticeBoard;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.ui.Themes;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * On screen, the fixes of the window: six notices, each seen as the ones before are closed (N-26), and
 * the Recentes of the Início with the new name of a card renamed in the app and outside it (N-45).
 * Only runs with: mvn test -Dcapture=true -Dtest=LowFixesScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class LowFixesScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path root;

    @Test
    void sixNoticesAreEachSeen() throws Exception {
        boolean warned = Themes.flashWarning();
        try (Vault vault = Vault.open(Files.createDirectories(root.resolve("acervo")))) {
            MainView[] view = new MainView[1];
            Hands.play(() -> {
                Themes.setFlashWarning(false);
                view[0] = new MainView(vault);
                return view[0];
            }, 1200, 800, CSS, hands -> {
                hands.pause(30);
                hands.then(() -> {
                    NoticeBoard board = view[0].day().board();
                    for (int i = 1; i <= 6; i++) {
                        board.show(new NoticeBoard.Notice("aviso-" + i, "Lembrete", "Aviso " + i, "Prova de cálculo",
                                Color.web("#7FC890"), List.of(new NoticeBoard.Action("Fechar", () -> {
                        }))));
                    }
                    board.toFront();
                });
                hands.pause(20);
                hands.check(() -> shown(view[0]).equals(List.of("Aviso 3", "Aviso 4", "Aviso 5", "Aviso 6")),
                        () -> "shown: " + shown(view[0]));
                hands.capture("avisos-1-seis-mostrados.png");
                hands.click(() -> button(view[0], "Aviso 6"));
                hands.click(() -> button(view[0], "Aviso 5"));
                hands.pause(10);
                hands.check(() -> shown(view[0]).equals(List.of("Aviso 1", "Aviso 2", "Aviso 3", "Aviso 4")),
                        () -> "after closing two: " + shown(view[0]));
                hands.capture("avisos-2-os-antigos-voltam.png");
                hands.then(() -> view[0].attempt(view[0]::close));
            });
        } finally {
            Themes.setFlashWarning(warned);
        }
    }

    @Test
    void theRecentesShowTheNewNameOfACard() throws Exception {
        boolean warned = Themes.flashWarning();
        try (Vault vault = Vault.open(Files.createDirectories(root.resolve("acervo")))) {
            Track track = vault.createTrack("Cálculo");
            Card card = new LevelEditor(vault, track).createCard("Limites", null);
            MainView[] view = new MainView[1];
            Hands.play(() -> {
                Themes.setFlashWarning(false);
                view[0] = new MainView(vault);
                view[0].openTrack(track);
                view[0].openHome();
                return view[0];
            }, 1200, 800, CSS, hands -> {
                hands.pause(30);
                hands.capture("recentes-1-antes.png");
                hands.then(() -> {
                    view[0].renameCard(card.id(), 100, 100, 200);
                    TextField field = (TextField) view[0].graphArea.lookup(".rename-field");
                    field.setText("Limites laterais");
                    field.fireEvent(new javafx.event.ActionEvent());
                });
                hands.pause(20);
                hands.check(() -> titles(view[0]).contains("Limites laterais"), () -> "renamed in the app: " + titles(view[0]));
                hands.capture("recentes-2-renomeado-no-app.png");
                hands.then(() -> {
                    Path file = vault.root().resolve(track.folder()).resolve(".properties/cards/" + card.id() + ".yaml");
                    try {
                        Files.writeString(file, Files.readString(file).replace("Limites laterais", "Limites de fora"));
                    } catch (java.io.IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                    view[0].outside.seen(file);
                    view[0].outside.apply();
                });
                hands.pause(20);
                hands.check(() -> titles(view[0]).contains("Limites de fora"), () -> "renamed outside: " + titles(view[0]));
                hands.capture("recentes-3-renomeado-por-fora.png");
                hands.then(() -> view[0].attempt(view[0]::close));
            });
        } finally {
            Themes.setFlashWarning(warned);
        }
    }

    /** The titles of the notices on the board, from the top. */
    private static List<String> shown(MainView view) {
        return view.day().board().getChildren().stream()
                .map(box -> box.lookupAll(".label").stream().filter(Label.class::isInstance).map(n -> ((Label) n).getText())
                        .filter(text -> text.startsWith("Aviso")).findFirst().orElse(""))
                .toList();
    }

    /** The Fechar button of the notice with this title. */
    private static Node button(MainView view, String title) {
        return view.day().board().getChildren().stream()
                .filter(box -> box.lookupAll(".label").stream().anyMatch(n -> n instanceof Label l && l.getText().equals(title)))
                .flatMap(box -> box.lookupAll(".button").stream())
                .filter(n -> n instanceof javafx.scene.control.Button b && "Fechar".equals(b.getText()))
                .findFirst().orElseThrow();
    }

    private static List<String> titles(MainView view) {
        return view.homeView.getContent().lookupAll(".home-title").stream().map(Node.class::cast)
                .filter(Label.class::isInstance).map(n -> ((Label) n).getText()).toList();
    }
}
