package io.github.luanfrombrazil.kvasir.graph.layout;

import io.github.luanfrombrazil.kvasir.graph.Graph;

import java.util.Map;

/**
 * A layout with snap columns: the user drags a card sideways to choose its column (D-83).
 * The columns are never drawn.
 */
public interface ColumnLayout extends Layout {

    /** The column of each arranged card. Loose cards the user never put in a column are left out. */
    Map<String, Integer> columns(Graph graph);

    /** The x of the center of a column. */
    double columnX(int column);

    /** The column whose center is closest to this x, which holds most of a card centered there. */
    int columnAt(double x);

    /** Whether the card may go to this column: right of all its prerequisites, left of all its dependents. */
    boolean allows(Graph graph, String id, int column);
}
