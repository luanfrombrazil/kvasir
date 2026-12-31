package io.github.luanfrombrazil.kvasir.graph.view.data;

import javafx.scene.image.Image;
import javafx.scene.paint.Color;

import java.time.LocalDate;
import java.util.List;

/**
 * The shape a card is drawn with, and what only that shape shows (D-82). The shape changes the
 * drawing only: every card keeps its state, tasks and connections. Not sealed: a module outside the graph
 * can have a look of its own, drawn by the painter it gives to {@code ShapePainters.register}.
 */
public interface Look {

    Topic TOPIC = new Topic();

    /**
     * The plain card, with the state stripe.
     *
     * @param done for a card with a state and no tasks, whether it is done, drawn as the check that
     *             finishes it; null for a card that has no check
     */
    record Topic(Boolean done) implements Look {

        public Topic() {
            this(null);
        }
    }

    /**
     * A binder: a tab in the state's color, a pile of cards behind and the inner graph as dots.
     *
     * @param preview the inner cards, each with its state color and its column in the inner graph
     * @param done    finished inner cards
     */
    record Container(List<Dot> preview, int done, int total, List<Link> links, String date,
                     List<Section> sections) implements Look {

        public Container(List<Dot> preview, int done, int total) {
            this(preview, done, total, List.of(), null, List.of());
        }

        public Container(List<Dot> preview, int done, int total, List<Link> links, String date) {
            this(preview, done, total, links, date, List.of());
        }
    }

    /**
     * A block of the expanded Módulo (D-98): the Módulo's own content first, untitled, then one
     * block per inner card, titled with its name.
     *
     * @param color the inner card's state color, or null for the Módulo's own block
     */
    record Section(String title, Color color, List<Item> items) {
    }

    /**
     * One line of a block: a task, a date or a text.
     *
     * @param cardId the card the line belongs to, so its checkbox ticks that card
     * @param task   the index of the task in that card, or -1 for a line that is not a task
     * @param detail the second line, such as "28/11" for a date, or null
     * @param icon   "calendar" or "document" for lines that are not tasks, or null
     */
    record Item(String cardId, int task, String text, String detail, boolean done, String icon) {
    }

    /**
     * A connection of the inner graph, between two dots of the preview.
     *
     * @param from the index of the prerequisite in the preview
     * @param to   the index of the dependent
     */
    record Link(int from, int to) {
    }

    /**
     * One inner card in the binder's preview.
     *
     * @param current whether it is where the work is now, which the open Módulo's preview centers on
     */
    record Dot(Color color, int column, String title, boolean current) {

        public Dot(Color color, int column) {
            this(color, column, "", false);
        }

        public Dot(Color color, int column, String title) {
            this(color, column, title, false);
        }
    }

    /**
     * A ticket: a stub with the deadline's day, a perforation, the tasks and a countdown.
     *
     * @param due  the day of the deadline, or null
     * @param done   whether the activity is finished
     * @param doneOn the day it was finished, or null when it is not or the day is not known
     */
    record Task(LocalDate due, boolean done, LocalDate doneOn) implements Look {

        public Task(LocalDate due, boolean done) {
            this(due, done, null);
        }
    }

    /**
     * A sheet of glass in the note's color, held by translucent tape.
     *
     * @param color     the chosen color, or null for grey
     * @param tapeAngle the tape's tilt, in degrees
     */
    record Note(Color color, Tape tape, double tapeAngle) implements Look {
    }

    /** Where the tape holds the note. */
    enum Tape { CENTER, OFFSET, TWO_CORNERS, ONE_CORNER }

    /**
     * The card of a video, as on YouTube.
     *
     * @param title     the title of the video, or null to show the card's
     * @param channel   or null
     * @param duration  such as "12:34", or null
     * @param thumbnail its picture, maybe still loading, or null
     * @param link      what the play button opens, or null without a video
     * @param done      whether the card is finished
     * @param published the day it came out, as shown, such as "12/03/2021", or null
     */
    record Video(String title, String channel, String duration, Image thumbnail, String link, boolean done,
                 String published)
            implements Look {

        public Video(String title, String channel, String duration, Image thumbnail, String link, boolean done) {
            this(title, channel, duration, thumbnail, link, done, null);
        }

        /** The picture once it can be drawn, or null. */
        public Image ready() {
            return thumbnail != null && thumbnail.getProgress() >= 1 && !thumbnail.isError()
                    && thumbnail.getWidth() > 0 ? thumbnail : null;
        }
    }


    /**
     * A repository on GitHub, drawn as a terminal (D-109).
     *
     * @param owner     who owns it, or null before its data
     * @param name      the repository's name, or the card's title before its data
     * @param message   the first line of the last commit, or null
     * @param sha       the last commit's short id, or null
     * @param branch    the default branch, or null
     * @param when      how long ago the last commit was, such as "há 2 h", or null
     * @param languages the languages with their share of the code, the largest first
     * @param readme    the start of the README in Markdown, or null
     * @param url       the repository's page, which the link button opens
     */
    record Project(String owner, String name, String message, String sha, String branch, String when, int stars,
                   int issues, int pulls, List<Language> languages, String description, List<String> topics,
                   String readme, String url) implements Look {

        public Project {
            languages = languages == null ? List.of() : List.copyOf(languages);
            topics = topics == null ? List.of() : List.copyOf(topics);
        }
    }

    /** One language of a repository: its share from 0 to 1 and its color on GitHub. */
    record Language(String name, double share, Color color) {
    }

    /** A deck of flashcards: its cover, a ring with today's cards and the counts. */
    record Deck(int newCards, int learning, int review, int cards) implements Look {

        /** A deck whose cards are all due today. */
        public Deck(int newCards, int learning, int review) {
            this(newCards, learning, review, newCards + learning + review);
        }

        /** The cards to study today. */
        public int due() {
            return newCards + learning + review;
        }
    }

    /**
     * One flashcard, only inside its deck. The answer stays blurred until it is revealed.
     *
     * @param dueInDays days until the next review
     */
    record Flashcard(String deck, Color deckColor, String question, String answer, int dueInDays) implements Look {
    }

    /**
     * A file placed in the graph.
     *
     * @param extension such as "pdf", without the dot; empty for none
     * @param thumbnail the page, cover or picture, or null while there is none
     */
    record File(String extension, Image thumbnail) implements Look {

        /** The extension of a file name, in lower case. */
        public static String extensionOf(String name) {
            int dot = name.lastIndexOf('.');
            return dot <= 0 || dot == name.length() - 1 ? "" : name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
        }
    }
}
