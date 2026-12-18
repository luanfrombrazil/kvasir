package io.github.luanfrombrazil.kvasir.kanban;

import javafx.scene.paint.Color;

import java.util.List;

/**
 * One column of the board: an option of the grouped property, in the option's order and color.
 *
 * @param id    the option, or null for the "Sem valor" column of the cards without it
 * @param cards already in the order the board shows them
 */
public record KanbanColumn(String id, String name, Color color, List<KanbanCard> cards) {
}
