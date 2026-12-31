package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * On screen: cards with an arrow and a link between them show the arrow alone, a link of cards no
 * arrow joins stays dashed, and zoomed all the way in the cards and the grid are as large as they get.
 * Only runs with: mvn test -Dcapture=true -Dtest=LinkAndZoomScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class LinkAndZoomScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    private GraphView view;

    @Test
    void theArrowAloneAndTheClosestZoom() throws Exception {
        List<Node> nodes = List.of(new Node("teste", null, null), new Node("cifrao", null, null),
                new Node("segundo", null, null), new Node("novo", null, null), new Node("solto", null, null));
        List<Edge> arrows = List.of(new Edge("teste", "cifrao"), new Edge("cifrao", "segundo"), new Edge("segundo", "novo"));
        // Links over three of the arrows, one of them the other way round, and one to a card no arrow reaches.
        List<Edge> links = List.of(new Edge("teste", "cifrao"), new Edge("segundo", "cifrao"), new Edge("segundo", "novo"),
                new Edge("cifrao", "solto"));
        Map<String, CardData> cards = new LinkedHashMap<>();
        for (String[] card : new String[][]{{"teste", "Teste"}, {"cifrao", "Teste$$"}, {"segundo", "Teste"},
                {"novo", "Novo card"}, {"solto", "Solto"}}) {
            cards.put(card[0], new CardData(card[0], card[1], Color.web("#e5484d"), 0, 0.5, List.of(), List.of(),
                    false, false, false, false));
        }
        Hands.play(() -> view = new GraphView(new ViewParameters(), new DependencyLayout()), 1600, 800, CSS, hands -> {
            hands.then(() -> view.show(new Graph(nodes, arrows, links), cards, List.of()));
            hands.pause(60);
            hands.then(() -> {
                GraphView.Visual at = view.visuals.get("cifrao");
                view.camera().zoomAtCursor(800, 400, 1 / view.camera().scale());
                view.camera().centerOn(at.x + 200, at.y, 1600, 800);
            });
            hands.pause(60);
            hands.capture("grafo-seta-sem-link.png");
            hands.then(() -> {
                GraphView.Visual at = view.visuals.get("cifrao");
                view.camera().zoomAtCursor(800, 400, 1000);
                view.camera().centerOn(at.x, at.y, 1600, 800);
            });
            hands.pause(60);
            hands.capture("grafo-zoom-maximo.png");
        });
    }
}
