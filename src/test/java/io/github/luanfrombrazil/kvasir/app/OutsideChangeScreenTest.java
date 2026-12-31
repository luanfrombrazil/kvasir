package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * On screen, with the real folder watcher: a card renamed by another program shows its new title
 * in the graph, and the app's own save reads nothing again. Only runs with:
 * mvn test -Dcapture=true -Dtest=OutsideChangeScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class OutsideChangeScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path root;

    private MainView view;

    @Test
    void aCardRenamedOutsideShowsItsNewTitle() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            Card card = setup.createCard("Limites", null);
            setup.createCard("Derivadas", null);
            Path file = root.resolve(track.folder()).resolve(".properties/cards/" + card.id() + ".yaml");
            Hands.play(() -> view = new MainView(vault), 1440, 900, CSS, hands -> {
                hands.pause(30);
                hands.capture("fora-antes.png");
                Track[] before = new Track[1];
                hands.then(() -> {
                    before[0] = vault.tracks().getFirst();
                    // The app's own save of the same card.
                    try {
                        view.editor.setTitle(view.editor.track().cards().getFirst(), "Limites I");
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
                hands.pause(90);
                hands.check(() -> vault.tracks().getFirst() == before[0], () -> "the app's own save read the track again");
                hands.then(() -> {
                    try {
                        Files.writeString(file, Files.readString(file).replace("title: Limites I", "title: Limites de fora"));
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
                hands.pause(120);
                hands.check(() -> view.editor.track().cards().stream().anyMatch(c -> c.title().equals("Limites de fora")),
                        () -> "the graph still has the old title");
                hands.capture("fora-depois.png");
            });
        }
    }
}
