package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.mcp.McpTools;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * On screen: the AI proposes a card and then a dependency that would close a cycle through it;
 * the cycle is refused and only the card shows in the graph as a proposal. Only runs with:
 * mvn test -Dcapture=true -Dtest=ProposedCycleScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ProposedCycleScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path root;

    private MainView view;

    @Test
    void aCycleThroughAProposedCardNeverReachesTheGraph() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            track.setAiVisible(true);
            vault.saveTrack(track);
            LevelEditor setup = new LevelEditor(vault, track);
            Card limits = setup.createCard("Limites", null);
            Card derivatives = setup.createCard("Derivadas", null);
            setup.connect(limits.id(), derivatives.id());
            McpTools.Result[] results = new McpTools.Result[2];
            Hands.play(() -> view = new MainView(vault), 1440, 900, CSS, hands -> {
                hands.pause(30);
                hands.then(() -> {
                    McpTools tools = new McpTools(view.ai().access());
                    results[0] = tools.call("propose_topic", Map.of("track_id", track.id(), "title", "Séries",
                            "dependencies", List.of(derivatives.id())));
                    String reference = String.valueOf(((Map<?, ?>) results[0].structured()).get("reference"));
                    results[1] = tools.call("propose_card_change", Map.of("card_id", limits.id(),
                            "add_dependencies", List.of(reference)));
                });
                hands.pause(30);
                hands.check(() -> !results[0].error(), () -> "the card was refused");
                hands.check(() -> results[1].error(), () -> "the cycle was taken");
                hands.check(() -> view.ai().draft().changes().size() == 1, () -> "the draft has " + view.ai().draft().changes());
                hands.capture("ciclo-proposto.png");
            });
        }
    }
}
