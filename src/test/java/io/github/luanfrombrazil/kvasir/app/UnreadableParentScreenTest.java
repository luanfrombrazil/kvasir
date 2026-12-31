package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * On screen: a Módulo whose file broke is left out of the graph with its inner cards, which do not
 * fall to the root; once the file is fixed, the Módulo opens with its inner graph as before. Only
 * runs with:
 * mvn test -Dcapture=true -Dtest=UnreadableParentScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class UnreadableParentScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path root;

    private MainView view;

    @Test
    void theInnerGraphWaitsForItsModulo() throws Exception {
        String moduleId;
        String otherId;
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            Card module = setup.createCard("Limites", null);
            otherId = setup.createCard("Derivadas", null).id();
            vault.createCard(track, module, "Limites laterais");
            vault.createCard(track, module, "Continuidade");
            moduleId = module.id();
        }
        Path file;
        try (Stream<Path> files = Files.walk(root)) {
            file = files.filter(f -> f.getFileName().toString().equals(moduleId + ".yaml")).findFirst().orElseThrow();
        }
        String good = Files.readString(file);
        Files.writeString(file, "id: [quebrado\n");
        try (Vault vault = Vault.open(root)) {
            Hands.play(() -> view = new MainView(vault), 1440, 900, CSS, hands -> {
                hands.pause(30);
                hands.then(() -> view.openCard(otherId));
                hands.pause(30);
                hands.check(() -> view.editor.level().size() == 1, () -> "the inner cards fell to the root: " + view.editor.level());
                hands.capture("modulo-quebrado.png");
            });
        }
        Files.writeString(file, good);
        try (Vault vault = Vault.open(root)) {
            Hands.play(() -> view = new MainView(vault), 1440, 900, CSS, hands -> {
                hands.pause(30);
                hands.then(() -> view.openCard(moduleId));
                hands.pause(30);
                hands.check(() -> view.editor.track().cards().size() == 2 && view.editor.track().cards().stream()
                        .anyMatch(c -> c.id().equals(moduleId) && c.innerCards().size() == 2),
                        () -> "the Módulo did not come back with its inner cards");
                hands.capture("modulo-consertado.png");
            });
        }
    }
}
