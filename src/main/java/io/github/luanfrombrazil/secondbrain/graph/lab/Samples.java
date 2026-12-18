package io.github.luanfrombrazil.secondbrain.graph.lab;

import io.github.luanfrombrazil.secondbrain.graph.view.GraphRenderer;
import io.github.luanfrombrazil.secondbrain.graph.view.data.PointNote;
import io.github.luanfrombrazil.secondbrain.graph.view.data.CardData;
import io.github.luanfrombrazil.secondbrain.graph.view.data.Look;
import io.github.luanfrombrazil.secondbrain.graph.Edge;
import io.github.luanfrombrazil.secondbrain.graph.Graph;
import io.github.luanfrombrazil.secondbrain.graph.Node;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Generates sample graphs for the lab. The same size always gives the same graph. */
public final class Samples {

    public record Sample(Graph graph, Map<String, CardData> cards, List<PointNote> pointNotes) {
    }

    private static final String[][] AREAS = {
            {"Matemática", "Cálculo", "Álgebra Linear", "EDO", "EDP", "Estatística", "Séries"},
            {"Programação", "Programação", "Algoritmos", "Banco de Dados", "Compiladores", "POO"},
            {"Hardware", "Circuitos", "Sistemas Digitais", "Arquitetura", "Sistemas Operacionais"},
            {"Redes", "Redes", "Sistemas Distribuídos", "Segurança"},
            {"IA e dados", "Ciência de Dados", "Inteligência Artificial", "Otimização"},
    };
    private static final double LOOSE_SHARE = 0.06;
    private static final double SECOND_PARENT_CHANCE = 0.25;
    private static final double LINK_CHANCE = 0.15;
    private static final int MAX_CHILDREN = 3;

    private Samples() {
    }

    public static Sample generate(int size) {
        Random random = new Random(42);
        List<Node> nodes = new ArrayList<>();
        List<Edge> connections = new ArrayList<>();
        List<Edge> links = new ArrayList<>();
        Map<String, CardData> cards = new LinkedHashMap<>();
        List<List<String>> byArea = new ArrayList<>();
        Map<String, Integer> childCount = new LinkedHashMap<>();
        for (int i = 0; i < AREAS.length; i++) {
            byArea.add(new ArrayList<>());
        }

        int looseCards = (int) Math.ceil(size * LOOSE_SHARE);
        for (int i = 0; i < size; i++) {
            String id = String.format("c%04d", i);
            childCount.put(id, 0);
            boolean loose = i >= size - looseCards;
            int area = i % AREAS.length;
            String[] names = AREAS[area];
            String title = names[1 + i % (names.length - 1)] + " " + roman(byArea.get(area).size() / (names.length - 1) + 1);
            nodes.add(new Node(id, loose ? null : names[0], null));
            cards.put(id, card(id, title, random));

            if (!loose) {
                List<String> sameArea = byArea.get(area);
                String parent = pickParent(sameArea, childCount, random);
                if (parent != null) {
                    connections.add(new Edge(parent, id));
                    childCount.merge(parent, 1, Integer::sum);
                }
                if (i > AREAS.length && random.nextDouble() < SECOND_PARENT_CHANCE) {
                    String other = String.format("c%04d", random.nextInt(i));
                    boolean duplicate = other.equals(parent);
                    boolean isLoose = nodes.stream().anyMatch(n -> n.id().equals(other) && n.folder() == null);
                    if (!duplicate && !isLoose) {
                        connections.add(new Edge(other, id));
                    }
                }
                if (i > 2 && random.nextDouble() < LINK_CHANCE) {
                    links.add(new Edge(String.format("c%04d", random.nextInt(i)), id));
                }
                sameArea.add(id);
            }
        }

        List<PointNote> pointNotes = new ArrayList<>();
        for (int i = 0; i < size; i += 2) {
            String id = String.format("c%04d", i);
            pointNotes.add(new PointNote("O Andar do Bêbado", List.of(id)));
            pointNotes.add(new PointNote("Artigo " + (i + 1) + ".pdf", List.of(id)));
        }
        return new Sample(new Graph(nodes, connections, links), cards, pointNotes);
    }


    /** One card of each shape (D-82), and a note with each tape, to compare them side by side. */
    public static Sample shapes() {
        List<Node> nodes = new ArrayList<>();
        Map<String, CardData> cards = new LinkedHashMap<>();
        java.time.LocalDate today = java.time.LocalDate.now();
        Color deckBlue = Color.web("#3574f0");
        // As in the screens: three done in a row, then the path forks in two, each going on to one more.
        Color gray = Color.web("#7a7e86");
        List<Look.Dot> inner = List.of(new Look.Dot(GraphRenderer.COLOR_DONE, 0), new Look.Dot(GraphRenderer.COLOR_DONE, 1),
                new Look.Dot(GraphRenderer.COLOR_DONE, 2), new Look.Dot(GraphRenderer.COLOR_IN_PROGRESS, 3),
                new Look.Dot(GraphRenderer.COLOR_AVAILABLE, 3), new Look.Dot(gray, 4), new Look.Dot(gray, 4));
        List<Look.Link> innerLinks = List.of(new Look.Link(0, 1), new Look.Link(1, 2), new Look.Link(2, 3),
                new Look.Link(2, 4), new Look.Link(3, 5), new Look.Link(4, 6));
        add(nodes, cards, shaped("container", "Cálculo II", GraphRenderer.COLOR_IN_PROGRESS, List.of(), true,
                new Look.Container(inner, 3, 7, innerLinks, "Prova 1 · 28/11")));
        add(nodes, cards, shaped("topic", "Limites", GraphRenderer.COLOR_DONE,
                List.of(new CardData.Task("Lista 1", true), new CardData.Task("Lista 2", true)), false, Look.TOPIC));
        add(nodes, cards, shaped("task", "Entregar a lista 3", GraphRenderer.COLOR_IN_PROGRESS,
                List.of(new CardData.Task("Questões 1 a 5", true), new CardData.Task("Passar a limpo", false)), false,
                new Look.Task(today.plusDays(4), false)));
        add(nodes, cards, shaped("task-done", "Prova 1", GraphRenderer.COLOR_DONE, List.of(), false,
                new Look.Task(today.minusDays(6), true, today.minusDays(7))));
        Look.Tape[] tapes = Look.Tape.values();
        String[] colors = {"#F2D16B", "#F29BB5", "#7FC890", "#8EC5F2", "#C3A6F2", null};
        String[] titles = {"Ideia para o TCC", "Dúvida da aula", "Citação boa", "Lembrar de revisar", "Leitura",
                "Rascunho"};
        double[] angles = {-2.5, 1.5, 3, -1, 2, -3};
        for (int i = 0; i < colors.length; i++) {
            add(nodes, cards, shaped("note-" + i, titles[i], GraphRenderer.COLOR_AVAILABLE,
                    i == 0 ? List.of(new CardData.Task("Comparar com o artigo", false)) : List.of(), false,
                    new Look.Note(colors[i] == null ? null : Color.web(colors[i]), tapes[i % tapes.length], angles[i])));
        }
        add(nodes, cards, shaped("deck", "Cálculo · fórmulas", GraphRenderer.COLOR_IN_PROGRESS, List.of(), false,
                new Look.Deck(5, 3, 8, 42)));
        add(nodes, cards, shaped("flashcard", "Derivada", GraphRenderer.COLOR_AVAILABLE, List.of(), false,
                new Look.Flashcard("Cálculo · fórmulas", deckBlue, "d/dx sen(x) = ?", "cos(x)", 3)));
        add(nodes, cards, shaped("file-pdf", "Stewart - Cálculo.pdf", Color.web("#8f7fd1"), List.of(), false,
                new Look.File("pdf", null)));
        add(nodes, cards, shaped("file-epub", "O Andar do Bêbado.epub", Color.web("#8f7fd1"), List.of(), false,
                new Look.File("epub", null)));
        return new Sample(new Graph(nodes, List.of(), List.of()), cards, List.of());
    }

    /** Loose cards, each fixed in its place of a grid of four columns. */
    private static void add(List<Node> nodes, Map<String, CardData> cards, CardData card) {
        int i = nodes.size();
        nodes.add(new Node(card.id(), null, new io.github.luanfrombrazil.secondbrain.graph.Point(
                (i % 4 - 1.5) * (Node.WIDTH + 70), (i / 4 - 1) * (Node.HEIGHT + 70))));
        cards.put(card.id(), card);
    }

    private static CardData shaped(String id, String title, Color color, List<CardData.Task> tasks, boolean inner,
                                   Look look) {
        int done = (int) tasks.stream().filter(CardData.Task::done).count();
        boolean file = look instanceof Look.File;
        return new CardData(id, title, color, tasks.isEmpty() ? 0 : (double) done / tasks.size(), 0.6, tasks,
                List.of(), inner, !tasks.isEmpty() && look == Look.TOPIC, false, file, look);
    }

    private static String pickParent(List<String> candidates, Map<String, Integer> childCount, Random random) {
        List<String> available = candidates.stream().filter(c -> childCount.get(c) < MAX_CHILDREN).toList();
        if (available.isEmpty()) {
            return null;
        }
        // Prefers the most recent, so the trees gain depth.
        int recent = Math.min(available.size(), 4);
        return available.get(available.size() - 1 - random.nextInt(recent));
    }

    private static CardData card(String id, String title, Random random) {
        double progress;
        Color color;
        switch (random.nextInt(4)) {
            case 0 -> {
                color = GraphRenderer.COLOR_DONE;
                progress = 1;
            }
            case 1 -> {
                color = GraphRenderer.COLOR_IN_PROGRESS;
                progress = 0.2 + random.nextDouble() * 0.7;
            }
            case 2 -> {
                color = GraphRenderer.COLOR_AVAILABLE;
                progress = 0;
            }
            default -> {
                color = GraphRenderer.COLOR_BLOCKED;
                progress = 0;
            }
        }
        List<String> names = List.of("Lista 1", "Lista 2", "Revisão");
        int done = (int) Math.round(progress * names.size());
        List<CardData.Task> tasks = new java.util.ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            tasks.add(new CardData.Task(names.get(i), i < done));
        }
        return new CardData(id, title, color, progress, 0.2 + random.nextDouble() * 0.8, tasks,
                List.of(new CardData.Detail("Tipo", "Disciplina")), random.nextInt(4) == 0, true, false, false);
    }

    private static String roman(int n) {
        String[] numerals = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n <= numerals.length ? numerals[n - 1] : String.valueOf(n);
    }
}
