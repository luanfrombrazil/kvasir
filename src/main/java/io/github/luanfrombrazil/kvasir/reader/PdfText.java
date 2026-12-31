package io.github.luanfrombrazil.kvasir.reader;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The text of a PDF page with where each letter is, read with PDFBox, so it can be selected and
 * marked over the picture of the page. Places are fractions of the page, from its top left.
 */
final class PdfText {

    /** Where one letter sits, as fractions of the page: left, top, right, bottom. */
    record Box(double left, double top, double right, double bottom) {
        boolean contains(double x, double y) {
            return x >= left && x <= right && y >= top && y <= bottom;
        }

        double middleY() {
            return (top + bottom) / 2;
        }
    }

    /**
     * The text of one page, and the box of each of its characters; a space or line break that is
     * not printed has no box.
     */
    record Page(String text, List<Box> boxes) {

        static final Page EMPTY = new Page("", List.of());

        /** The place between two characters nearest to the point: inside a letter, on its line or nearest. */
        int indexAt(double x, double y) {
            int best = -1;
            double bestDistance = Double.MAX_VALUE;
            for (int i = 0; i < boxes.size(); i++) {
                Box box = boxes.get(i);
                if (box == null) {
                    continue;
                }
                if (box.contains(x, y)) {
                    return x > (box.left() + box.right()) / 2 ? i + 1 : i;
                }
                // Distance to the line counts much more than along it: the letter of the same line wins.
                double dy = y < box.top() ? box.top() - y : y > box.bottom() ? y - box.bottom() : 0;
                double dx = x < box.left() ? box.left() - x : x > box.right() ? x - box.right() : 0;
                double distance = dy * 20 + dx;
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = i;
                }
            }
            if (best < 0) {
                return 0;
            }
            Box box = boxes.get(best);
            return x > (box.left() + box.right()) / 2 ? best + 1 : best;
        }

        /** The boxes of the lines a range covers, one per line: left, top, right, bottom. */
        List<Box> lines(int start, int end) {
            List<Box> lines = new ArrayList<>();
            Box run = null;
            for (int i = Math.max(0, start); i < Math.min(end, boxes.size()); i++) {
                Box box = boxes.get(i);
                if (box == null) {
                    continue;
                }
                boolean sameLine = run != null && box.middleY() > run.top() && box.middleY() < run.bottom()
                        && box.left() >= run.left() - 0.002;
                if (sameLine) {
                    run = new Box(run.left(), Math.min(run.top(), box.top()), Math.max(run.right(), box.right()),
                            Math.max(run.bottom(), box.bottom()));
                } else {
                    if (run != null) {
                        lines.add(run);
                    }
                    run = box;
                }
            }
            if (run != null) {
                lines.add(run);
            }
            return lines;
        }
    }

    private PdfText() {
    }

    /** Reads one page, from 0. Called on the thread that reads the document. */
    static Page read(PDDocument document, int index) throws IOException {
        StringBuilder text = new StringBuilder();
        List<Box> boxes = new ArrayList<>();
        // The letters come where the page is seen, turned; its size comes as it is stored, unturned.
        int rotation = ((document.getPage(index).getRotation() % 360) + 360) % 360;
        boolean sideways = rotation == 90 || rotation == 270;
        // A little below the line the letters stand on, for the letters that go under it.
        double under = 0.002;
        PDFTextStripper stripper = new PDFTextStripper() {
            @Override
            protected void writeString(String string, List<TextPosition> positions) {
                for (TextPosition position : positions) {
                    String letters = position.getUnicode();
                    if (letters == null || letters.isEmpty()) {
                        continue;
                    }
                    double width = Math.max(1, sideways ? position.getPageHeight() : position.getPageWidth());
                    double height = Math.max(1, sideways ? position.getPageWidth() : position.getPageHeight());
                    // Where the letter starts on the line it stands on, how far it goes along it and how tall it is,
                    // seen on the turned page. The line runs where the page's turn and the text's own turn take it:
                    // down, left or up, as a landscape page whose text is turned back runs to the right.
                    double x = position.getX() / width;
                    double y = position.getY() / height;
                    double along = position.getWidthDirAdj();
                    double tall = position.getHeight();
                    int runs = Math.floorMod(rotation - Math.round(position.getDir() / 90f) * 90, 360);
                    Box box = switch (runs) {
                        case 90 -> new Box(x - under, y, x + tall / width, y + along / height);
                        case 180 -> new Box(x - along / width, y - under, x, y + tall / height);
                        case 270 -> new Box(x - tall / width, y - along / height, x + under, y);
                        default -> new Box(x, y - tall / height, x + along / width, y + under);
                    };
                    for (int i = 0; i < letters.length(); i++) {
                        text.append(letters.charAt(i));
                        boxes.add(box);
                    }
                }
            }

            @Override
            protected void writeWordSeparator() {
                text.append(' ');
                boxes.add(null);
            }

            @Override
            protected void writeLineSeparator() {
                text.append('\n');
                boxes.add(null);
            }
        };
        stripper.setSortByPosition(true);
        stripper.setStartPage(index + 1);
        stripper.setEndPage(index + 1);
        stripper.getText(document);
        return new Page(text.toString(), boxes);
    }
}
