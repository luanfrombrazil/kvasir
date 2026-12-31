package io.github.luanfrombrazil.kvasir.graph;

import io.github.luanfrombrazil.kvasir.graph.layout.dependency.Columns;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The snap columns of the dependency layout (D-83). */
class ColumnsTest {

    /** @param ids each id, with ":n" to put it in column n */
    private static Graph graph(List<String> ids, String... edges) {
        List<Node> nodes = ids.stream().map(entry -> {
            String[] parts = entry.split(":");
            return new Node(parts[0], null, null, parts.length > 1 ? Integer.valueOf(parts[1]) : null);
        }).toList();
        List<Edge> list = new ArrayList<>();
        for (String edge : edges) {
            String[] parts = edge.split(">");
            list.add(new Edge(parts[0], parts[1]));
        }
        return new Graph(nodes, list, List.of());
    }

    @Test
    void withoutChosenColumnsEachCardTakesTheFirstColumnItsChainAllows() {
        Graph g = graph(List.of("a", "b", "c", "d", "e"), "a>b", "b>c", "a>d", "c>d", "e>d");
        Map<String, Integer> columns = Columns.assign(g);
        for (Node node : g.nodes()) {
            assertEquals(g.layer(node.id()), columns.get(node.id()), node.id());
        }
    }

    @Test
    void aLooseCardPutInAColumnSitsBesideTheChain() {
        Graph g = graph(List.of("a", "b", "c", "x:2", "strip"), "a>b", "b>c");
        Map<String, Integer> columns = Columns.assign(g);
        assertEquals(2, columns.get("x"));
        assertFalse(columns.containsKey("strip"));

        Map<String, Point> pos = new DependencyLayout().compute(g);
        assertEquals(pos.get("c").x(), pos.get("x").x(), 1e-9);
        assertTrue(Math.abs(pos.get("c").y() - pos.get("x").y()) >= Node.HEIGHT);
        assertTrue(pos.get("strip").y() > pos.get("x").y());
    }

    @Test
    void aLooseCardPinnedToAPointLeavesItWhenPutInAColumn() {
        Graph g = graph(List.of("a", "b"), "a>b").withNode(new Node("x", null, new Point(900, 900)));
        assertFalse(Columns.assign(g).containsKey("x"));

        Graph moved = g.withColumn("x", 1);
        assertEquals(null, moved.node("x").fixed());
        assertEquals(1, Columns.assign(moved).get("x"));
        Map<String, Point> pos = new DependencyLayout().compute(moved);
        assertEquals(pos.get("b").x(), pos.get("x").x(), 1e-9);
        assertTrue(Math.abs(pos.get("b").y() - pos.get("x").y()) >= Node.HEIGHT);
    }

    @Test
    void aCardWithoutPrerequisitesPutInAColumnTakesItsDependentsAlong() {
        Map<String, Integer> columns = Columns.assign(graph(List.of("a", "b", "x:2", "y"), "a>b", "x>y"));
        assertEquals(2, columns.get("x"));
        assertEquals(3, columns.get("y"));
        assertEquals(0, columns.get("a"));
    }

    @Test
    void aDependentPutInAColumnPullsItsPrerequisitesLeftPastColumnZero() {
        Graph g = graph(List.of("a", "b", "c:0", "d"), "a>b", "b>c", "d>c");
        Map<String, Integer> columns = Columns.assign(g);
        assertEquals(0, columns.get("c"));
        assertEquals(-1, columns.get("b"));
        assertEquals(-2, columns.get("a"));
        assertEquals(-1, columns.get("d"));

        Map<String, Point> pos = new DependencyLayout().compute(g);
        assertEquals(0, pos.get("c").x(), 1e-9);
        assertTrue(pos.get("a").x() < pos.get("b").x());
        assertEquals(pos.get("a").y(), pos.get("b").y(), 1e-9);
        assertEquals((pos.get("b").y() + pos.get("d").y()) / 2, pos.get("c").y(), 1e-9);
    }

    @Test
    void aPrerequisiteThatWasNeverDraggedStaysInItsFirstColumnWhenThereIsRoom() {
        Map<String, Integer> columns = Columns.assign(graph(List.of("a", "b:5"), "a>b"));
        assertEquals(0, columns.get("a"));
        assertEquals(5, columns.get("b"));
    }

    @Test
    void aChosenColumnLeftOfAChosenPrerequisiteGivesWay() {
        Map<String, Integer> columns = Columns.assign(graph(List.of("a:3", "b:1", "c"), "a>b", "b>c"));
        assertEquals(3, columns.get("a"));
        assertEquals(4, columns.get("b"));
        assertEquals(5, columns.get("c"));
    }

    @Test
    void aCardOnlyDropsBetweenItsPrerequisitesAndItsDependents() {
        Graph g = graph(List.of("a", "b", "c:4", "loose"), "a>b", "b>c");
        DependencyLayout layout = new DependencyLayout();
        assertEquals(1, layout.columns(g).get("b"));
        assertTrue(layout.allows(g, "b", 1));
        assertTrue(layout.allows(g, "b", 3));
        assertFalse(layout.allows(g, "b", 0));
        assertFalse(layout.allows(g, "b", 4));
        assertTrue(layout.allows(g, "a", -7));
        assertFalse(layout.allows(g, "a", 1));
        assertTrue(layout.allows(g, "c", 2));
        assertTrue(layout.allows(g, "c", 40));
        assertTrue(layout.allows(g, "loose", -3));
        assertTrue(layout.allows(g, "loose", 9));
    }

    @Test
    void theColumnUnderMostOfTheCardIsTheClosestOne() {
        DependencyLayout layout = new DependencyLayout();
        double step = layout.columnX(1);
        assertEquals(0, layout.columnAt(step * 0.49));
        assertEquals(1, layout.columnAt(step * 0.51));
        assertEquals(-1, layout.columnAt(-step * 0.6));
        assertEquals(-2 * step, layout.columnX(-2), 1e-9);
    }

    @Test
    void aNewPrerequisiteGoesRightBeforeTheDependentAndItsChainStepsLeft() {
        // p > a sits in columns 0 and 1; b is a root in column 0. a becomes a prerequisite of b.
        Graph g = graph(List.of("p", "a", "b", "q", "r"), "p>a", "b>q", "r>q");
        Map<String, Integer> chosen = Columns.forConnection(g, "a", "b");
        assertEquals(Map.of("a", -1, "p", -2), chosen);

        Graph after = g;
        for (var entry : chosen.entrySet()) {
            after = after.withColumn(entry.getKey(), entry.getValue());
        }
        after = after.withConnection("a", "b");
        Map<String, Integer> columns = Columns.assign(after);
        assertEquals(0, columns.get("b"));
        assertEquals(-1, columns.get("a"));
        assertEquals(-2, columns.get("p"));
        assertEquals(1, columns.get("q"));
    }

    @Test
    void theCascadeKeepsAPrerequisiteLeftOfAllItsDependents() {
        // p feeds a (column 1) and z (column 1); a becomes a prerequisite of b in column 1.
        Graph g = graph(List.of("p", "a", "z", "s", "b"), "p>a", "p>z", "s>b");
        Map<String, Integer> chosen = Columns.forConnection(g, "a", "b");
        assertEquals(0, chosen.get("a"));
        assertEquals(-1, chosen.get("p"));
        assertFalse(chosen.containsKey("z"));
    }

    @Test
    void aPrerequisiteAlreadyLeftOfTheDependentDoesNotMove() {
        Graph g = graph(List.of("a", "b", "c"), "b>c");
        assertEquals(Map.of(), Columns.forConnection(g, "b", "c"));
        Graph chain = graph(List.of("x", "y", "z", "w"), "x>y", "y>z", "x>w");
        assertEquals(Map.of(), Columns.forConnection(chain, "w", "z"));
    }

    @Test
    void aLooseCardThatBecomesAPrerequisiteGoesRightBeforeTheDependent() {
        Graph g = graph(List.of("a", "b", "c", "loose"), "a>b", "b>c");
        assertEquals(Map.of("loose", 1), Columns.forConnection(g, "loose", "c"));
        Graph fixed = g.withNode(new Node("pinned", null, new Point(10, 10)));
        assertEquals(Map.of("pinned", -1), Columns.forConnection(fixed, "pinned", "a"));
        assertEquals(Map.of(), Columns.forConnection(g, "a", "loose"));
    }

    @Test
    void theArrowRulesHoldWithChosenColumns() {
        Graph g = graph(List.of("r:-2", "a", "b", "only", "m1", "m2", "merge"),
                "r>a", "r>b", "a>only", "m1>merge", "m2>merge");
        Map<String, Point> pos = new DependencyLayout().compute(g);
        assertEquals(pos.get("r").y(), (pos.get("a").y() + pos.get("b").y()) / 2, 1e-9);
        assertEquals(pos.get("a").y(), pos.get("only").y(), 1e-9);
        assertEquals((pos.get("m1").y() + pos.get("m2").y()) / 2, pos.get("merge").y(), 1e-9);
    }

    @Test
    void cardsStayRightOfTheirPrerequisitesWithManyChosenColumns() {
        java.util.Random random = new java.util.Random(11);
        List<Node> nodes = new ArrayList<>();
        List<Edge> edges = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            Integer column = random.nextInt(5) == 0 ? random.nextInt(14) - 4 : null;
            nodes.add(new Node("n" + i, null, null, column));
            if (i > 0 && i % 10 != 0) {
                edges.add(new Edge("n" + random.nextInt(i), "n" + i));
            }
        }
        Graph g = new Graph(nodes, edges, List.of());
        Map<String, Point> pos = new DependencyLayout().compute(g);
        Map<String, Integer> columns = Columns.assign(g);
        for (Edge edge : g.connections()) {
            assertTrue(columns.get(edge.source()) < columns.get(edge.target()));
            assertTrue(pos.get(edge.source()).x() < pos.get(edge.target()).x());
        }
        for (Node node : g.nodes()) {
            if (node.column() != null) {
                assertTrue(columns.get(node.id()) >= node.column(), node.id());
            }
        }
        Map<Integer, List<Double>> rows = new HashMap<>();
        pos.forEach((id, p) -> rows.computeIfAbsent((int) Math.round(p.x()), k -> new ArrayList<>()).add(p.y()));
        rows.values().forEach(ys -> {
            ys.sort(Double::compare);
            for (int i = 1; i < ys.size(); i++) {
                assertTrue(ys.get(i) - ys.get(i - 1) >= Node.HEIGHT - 1e-6);
            }
        });
    }
}
