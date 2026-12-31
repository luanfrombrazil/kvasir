package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * On screen: the author's version of a card stands to its right, the cards after it move aside,
 * and redrawing many times moves nothing. Only runs with:
 * mvn test -Dcapture=true -Dtest=GhostBesideScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class GhostBesideScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    private GraphView view;

    @Test
    void theGhostStandsBesideItsCard() throws Exception {
        List<Node> nodes = List.of(new Node("limites", null, null), new Node("derivadas", null, null),
                new Node("integrais", null, null), new Node("series", null, null), new Node("autor", null, null));
        List<Edge> arrows = List.of(new Edge("limites", "derivadas"), new Edge("limites", "integrais"),
                new Edge("derivadas", "series"), new Edge("limites", "autor"));
        Map<String, CardData> cards = new LinkedHashMap<>();
        for (String[] card : new String[][]{{"limites", "Limites"}, {"derivadas", "Derivadas"}, {"integrais", "Integrais"},
                {"series", "Séries"}}) {
            cards.put(card[0], new CardData(card[0], card[1], Color.web("#6b7280"), 0, 0.5, List.of(), List.of(),
                    false, false, false, false));
        }
        cards.put("autor", new CardData("autor", "Derivadas do autor", Palette.AUTHOR, 0, 0.5, List.of(), List.of(),
                false, false, false, false));
        Hands.play(() -> view = new GraphView(new ViewParameters(), new DependencyLayout()), 1300, 700, CSS, hands -> {
            hands.then(() -> {
                view.setProposals(Map.of("autor", new Proposal("autor", Proposal.Kind.CHANGE, true)), Map.of(),
                        Map.of("autor", "derivadas"));
                view.show(new Graph(nodes, arrows, List.of()), cards, List.of());
            });
            hands.pause(60);
            hands.capture("fantasma-ao-lado.png");
            for (int pass = 0; pass < 10; pass++) {
                hands.then(() -> view.refresh(new Graph(nodes, arrows, List.of()), cards, List.of()));
                hands.pause(6);
            }
            hands.pause(60);
            hands.capture("fantasma-depois-de-dez-redesenhos.png");
        });
    }
}
