package io.github.luanfrombrazil.kvasir.reader;

import javafx.scene.Node;

import java.util.List;
import java.util.function.Consumer;

/** What the reader needs from a document, whatever its format: pages to turn and places to go. */
public interface Pages {

    /**
     * An entry of the table of contents, or a result of the search.
     *
     * @param depth  how deep in the table of contents, from 0
     * @param detail the page it starts on, or how far into the book when there are no pages
     */
    record Place(String title, int depth, String detail, Mark at) {
    }

    /**
     * Where the reading is.
     *
     * @param chapter  the chapter (EPUB) or the outline entry (PDF) the page is in, from 0
     * @param fraction how far into the chapter (EPUB) or the page number from 0 (PDF)
     */
    record Position(int chapter, double fraction) {
    }

    Node node();

    void apply(ReaderSettings settings);

    void next();

    void previous();

    void go(Position position);

    Position position();

    /** From 0 to 1, over the whole document. */
    double progress();

    /** Jumps to that fraction of the whole document (the progress bar). */
    void seek(double progress);

    /** "182 de 540", or "Cap. 3 de 12" for an EPUB. */
    String where();

    /** "4 páginas até o fim do capítulo". */
    String left();

    String chapterTitle();

    /** Where the chapters start on the progress bar, from 0 to 1. */
    List<Double> chapterMarks();

    List<Place> contents();

    /** Finds the text, possibly in the background, and hands back the places found. */
    void find(String text, Consumer<List<Place>> found);

    /** The number of pages, or 0 when the document has none (an EPUB). */
    int pageCount();

    /** The number of chapters of an EPUB, or 0 for a document of pages. */
    int chapterCount();

    /** The page shown, from 1, or 0 for an EPUB. */
    int page();

    /**
     * A mark made in the text: an underline in the note's color, with a note of its own or none.
     *
     * @param color the color of the underline, such as "#F2D16B"
     * @param text  the words marked, to list the marks
     * @param id    what \nota{…} names a mark with a note by, the same for every part of one mark; null for none
     */
    record Mark(int chapter, int block, int start, int end, String color, String note, String text, String id) {

        Mark(int chapter, int block, int start, int end, String color, String note, String text) {
            this(chapter, block, start, end, color, note, text, null);
        }

        /** Only a place in the text, with nothing marked: a bookmark, an entry of the contents. */
        static Mark at(int chapter, int block, int start) {
            return new Mark(chapter, block, start, start + 1, "", null, "");
        }
    }

    /** The marks of the document, drawn where they are; a document that cannot hold them ignores them. */
    default void setMarks(List<Mark> marks) {
    }

    /** The place at the start of what is shown. */
    Mark here();

    /** Whether a place is on the pages shown. */
    boolean shows(Mark mark);

    /** Where a mark is, to go to it. */
    Position positionOf(Mark mark);

    /** The page a mark is on, as "p. 182"; how far into the book when the text has no pages. */
    String pageOf(Mark mark);

    /** The title of the chapter a mark is in, or "". */
    String chapterOf(Mark mark);

    /** Text selected with the mouse; a document without selectable text never calls it. */
    default void onSelect(Consumer<SelectionLayer.Selected> listener) {
    }

    /** What the pages are fitted to: the whole page in the height of the reader, or its width. */
    enum Fit {HEIGHT, WIDTH}

    /**
     * How the pages of a document are shown.
     *
     * @param fit   what they are fitted to, or null for the size of the margins
     * @param turns how many quarter turns to the left, from 0 to 3
     */
    record View(Fit fit, int turns) {
        public static final View PLAIN = new View(null, 0);

        public View {
            turns = Math.floorMod(turns, 4);
        }

        View turned() {
            return new View(fit, turns + 1);
        }
    }

    /** Pages with a shape of their own, which can be fitted, zoomed and turned. */
    default boolean canTurn() {
        return false;
    }

    default View view() {
        return View.PLAIN;
    }

    /** Shows the pages that way, with the page being read still on screen. */
    default void setView(View view) {
    }

    /** What the next fit will be: the whole page first, then the width, and back. */
    default Fit nextFit() {
        return Fit.HEIGHT;
    }

    /** Makes the pages that many times bigger, or smaller. */
    default void zoom(double times) {
    }

    /** Slides, which can be shown in the presenter mode. */
    default boolean canPresent() {
        return false;
    }

    default boolean presenting() {
        return false;
    }

    /** The presenter mode: the slide big, the next one small in the corner and the notes of the slide under it. */
    default void setPresenting(boolean on) {
    }

    /** Called whenever the position changes. */
    void onMove(Runnable listener);

    default void close() {
    }
}
