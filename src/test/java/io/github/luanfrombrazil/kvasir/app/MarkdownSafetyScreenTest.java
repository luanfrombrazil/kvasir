package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.note.NoteFormat;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * On screen: a .md note written by someone else, with a script and an HTML picture that try to
 * open an address. The paper shows them as text and nothing opens. Only runs with:
 * mvn test -Dcapture=true -Dtest=MarkdownSafetyScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class MarkdownSafetyScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path root;

    private MainView view;

    @Test
    void aNoteFromOutsideShowsItsHtmlAsText() throws Exception {
        List<String> opened = new CopyOnWriteArrayList<>();
        MediaController.useBrowser(opened::add);
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Leituras");
            Card card = vault.createCard(track, null, "Nota de fora", NoteFormat.MD);
            Files.writeString(root.resolve(card.notePath()), """
                    ## Recebida numa trilha importada

                    <script>window.status = 'open:https://exemplo.com/sozinho'; window.status = '';</script>

                    <img src="x" onerror="window.status = 'open:https://exemplo.com/erro'; window.status = '';">

                    Um [link da web](https://exemplo.com) e um [arquivo ao lado](relatorio.pdf).
                    """);
            Hands.play(() -> view = new MainView(vault), 1440, 900, CSS, hands -> {
                hands.pause(30);
                hands.then(() -> {
                    view.openCard(card.id());
                    view.home.openCardNote(card.id());
                });
                hands.pause(90);
                hands.capture("markdown-seguro.png");
                hands.check(opened::isEmpty, () -> "the note opened " + opened + " by itself");
            });
        } finally {
            MediaController.useBrowser(null);
        }
    }
}
