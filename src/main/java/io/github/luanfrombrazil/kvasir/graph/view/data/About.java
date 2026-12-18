package io.github.luanfrombrazil.kvasir.graph.view.data;

import java.util.List;

/**
 * What the expanded forms show of a card besides its properties (D-106): who it is, when it is due
 * and, for a note, its text.
 *
 * @param type          the name of the card's type, or null
 * @param state         the name of its state, or null
 * @param context        where it lives, such as the track, or null
 * @param time          the weekday and the time of the deadline, such as "ter · 23:59", or null
 * @param reminders     the notices of the deadline, as said, such as "1 dia antes"
 * @param prerequisites the titles of the cards it depends on
 * @param body          the note's text in blocks, or empty
 */
public record About(String type, String state, String context, String time, List<String> reminders,
                    List<String> prerequisites, List<Block> body) {

    public About {
        reminders = List.copyOf(reminders);
        prerequisites = List.copyOf(prerequisites);
        body = List.copyOf(body);
    }

    /** One block of the note's text, as the compiled note shows it. */
    public record Block(Kind kind, String text) {
    }

    public enum Kind { HEADING, PARAGRAPH, BULLET, FORMULA }
}
