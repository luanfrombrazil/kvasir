package io.github.luanfrombrazil.kvasir.versions;

import io.github.luanfrombrazil.kvasir.ui.Hands;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * On screen: Baixar in a vault that lists a track whose link opens nowhere from here: the rest
 * comes, and Versões says which track did not. Only runs with:
 * mvn test -Dcapture=true -Dtest=BrokenSubmoduleScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class BrokenSubmoduleScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path temp;

    private VersionsView view;

    @Test
    void theTrackThatDidNotComeIsSaid() throws Exception {
        Path remote = BrokenSubmoduleTest.brokenVault(temp);
        Path other = temp.resolve("outro");
        BrokenSubmoduleTest.git(temp, "clone", "-q", remote.toUri().toString(), other.toString());
        Hands.play(() -> view = new VersionsView(new VaultVersions(other, () -> null, () -> "Teste"), new VersionsView.Host() {
            @Override
            public List<VaultVersions.Line> lines() {
                return List.of(BrokenSubmoduleTest.line(other));
            }

            @Override
            public void importTrack() {
            }

            @Override
            public Optional<String> publishLink(String name) {
                return Optional.empty();
            }

            @Override
            public void changed(String trackId) {
            }
        }), 1100, 600, CSS, hands -> {
            hands.then(() -> view.show(List.of(new VersionsView.Row(null, "Acervo geral",
                    new VaultVersions.Status(0, 0, 0, 1, true, null)))));
            hands.pause(10);
            hands.then(() -> view.lookupAll(".button").stream()
                    .filter(n -> n instanceof Button b && b.getText().equals("Baixar"))
                    .map(Button.class::cast).findFirst().orElseThrow().fire());
            hands.pause(240);
            hands.capture("versoes-trilha-nao-veio.png");
            hands.check(() -> view.lookupAll(".label").stream().anyMatch(n -> n instanceof Label l
                    && l.getText() != null && l.getText().contains("historia")), () -> "the track that did not come was not said");
        });
    }
}
