package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * On screen: the bin of the card editor with the card's note open and just typed in. The note
 * closes, does not come back to the track's folder, and the card does not come back when the vault
 * opens again. Only runs with:
 * mvn test -Dcapture=true -Dtest=DeletedCardNoteScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class DeletedCardNoteScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path root;

    private MainView view;

    @Test
    void theBinWithTheNoteOpen() throws Exception {
        Path note;
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            Card limits = setup.createCard("Limites", null);
            setup.createCard("Derivadas", null);
            note = root.resolve(limits.notePath());
            Hands.play(() -> view = new MainView(vault), 1440, 900, CSS, hands -> {
                hands.pause(30);
                hands.then(() -> {
                    view.openCard(limits.id());
                    view.home.openCardNote(limits.id());
                });
                hands.pause(30);
                hands.click(() -> hands.find(".code-area"));
                hands.then(() -> ((CodeArea) hands.find(".code-area")).insertText(0, "% escrito agora há pouco\n"));
                hands.pause(5);
                hands.capture("nota-antes-de-excluir.png");
                hands.click(() -> hands.find("Excluir card"));
                hands.pause(30);
                hands.check(() -> view.noteEditor == null, () -> "the note stayed open");
                hands.check(() -> !Files.exists(note), () -> "the note of the deleted card was written back");
                hands.capture("nota-depois-de-excluir.png");
            });
        }
        try (Vault again = Vault.open(root)) {
            if (again.tracks().getFirst().cards().size() != 1 || Files.exists(note)) {
                throw new AssertionError("the deleted card or its note came back");
            }
        }
    }
}
