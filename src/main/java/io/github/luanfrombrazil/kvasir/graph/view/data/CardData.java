package io.github.luanfrombrazil.kvasir.graph.view.data;

import javafx.scene.paint.Color;

import java.util.List;

/**
 * What the graph shows of a card. In phase 2 this comes from the real model.
 *
 * @param weight  from 0 to 1; sets the size of the dot
 * @param details the other properties, listed only when the card is expanded
 * @param isFile  a file placed in the graph, drawn as a file instead of a card
 * @param inError the system's error state (D-61): drawn faint red with a dashed border
 * @param look    the shape it is drawn with (D-82)
 * @param headline what a card without tasks shows under its title, or null for a thin card with only the title
 * @param about   what the expanded forms show besides the properties (D-106), or null
 */
public record CardData(String id, String title, Color stateColor, double progress, double weight,
                       List<Task> tasks, List<Detail> details, boolean hasInnerGraph, boolean showsProgress,
                       boolean inError, boolean isFile, Look look, Headline headline, About about) {

    public CardData {
        if (look == null) {
            look = isFile ? new Look.File(Look.File.extensionOf(title), null) : Look.TOPIC;
        }
    }

    public CardData(String id, String title, Color stateColor, double progress, double weight,
                    List<Task> tasks, List<Detail> details, boolean hasInnerGraph, boolean showsProgress,
                    boolean inError, boolean isFile, Look look, Headline headline) {
        this(id, title, stateColor, progress, weight, tasks, details, hasInnerGraph, showsProgress, inError, isFile,
                look, headline, null);
    }

    public CardData(String id, String title, Color stateColor, double progress, double weight,
                    List<Task> tasks, List<Detail> details, boolean hasInnerGraph, boolean showsProgress,
                    boolean inError, boolean isFile, Look look) {
        this(id, title, stateColor, progress, weight, tasks, details, hasInnerGraph, showsProgress, inError, isFile,
                look, null);
    }

    public CardData(String id, String title, Color stateColor, double progress, double weight,
                    List<Task> tasks, List<Detail> details, boolean hasInnerGraph, boolean showsProgress,
                    boolean inError, boolean isFile) {
        this(id, title, stateColor, progress, weight, tasks, details, hasInnerGraph, showsProgress, inError, isFile,
                null);
    }

    /** One line of the checklist. */
    public record Task(String text, boolean done) {
    }

    /**
     * One line of the expanded card. With a section it is drawn as in the screens: an icon, the
     * label and, below it, the value in small type, under the section's heading; without one, as
     * "label  value" in a plain list.
     *
     * @param section the heading it goes under, such as "Datas", or null
     * @param icon    "calendar", "document", "tag", "video" or "book", or null
     * @param image   the address of a picture drawn before the line, such as a video's thumbnail, or null
     * @param link    what a click on the line opens, such as the video, or null
     * @param ghost   drawn faded: what it names is gone, such as a book whose file went away
     */
    public record Detail(String label, String value, String section, String icon, String image, String link,
                         boolean ghost) {

        public Detail(String label, String value, String section, String icon, String image, String link) {
            this(label, value, section, icon, image, link, false);
        }

        public Detail(String label, String value, String section, String icon) {
            this(label, value, section, icon, null, null);
        }

        public Detail(String label, String value) {
            this(label, value, null, null);
        }
    }

    public int tasksDone() {
        return (int) tasks.stream().filter(Task::done).count();
    }

    public CardData withLook(Look newLook) {
        return new CardData(id, title, stateColor, progress, weight, tasks, details, hasInnerGraph, showsProgress,
                inError, isFile, newLook, headline, about);
    }
}
