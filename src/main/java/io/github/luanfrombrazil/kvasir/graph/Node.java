package io.github.luanfrombrazil.kvasir.graph;

/**
 * What the layouts need to know about a card.
 *
 * @param folder plain folder of the card, or null; only attracts its cards in the force layout
 * @param fixed  point where the loose card was created, or null
 * @param column the column the user chose in the dependency layout, or null for automatic (D-83)
 * @param height how tall the card is drawn: a card with nothing but its title is thinner, a video taller
 */
public record Node(String id, String folder, Point fixed, Integer column, double height) {

    public static final double WIDTH = 220;
    public static final double HEIGHT = 110;

    public Node(String id, String folder, Point fixed) {
        this(id, folder, fixed, null);
    }

    public Node(String id, String folder, Point fixed, Integer column) {
        this(id, folder, fixed, column, HEIGHT);
    }

    public Node withoutFixed() {
        return new Node(id, folder, null, column, height);
    }

    public Node withColumn(Integer newColumn) {
        return new Node(id, folder, fixed, newColumn, height);
    }

    public Node withHeight(double newHeight) {
        return new Node(id, folder, fixed, column, newHeight);
    }
}
