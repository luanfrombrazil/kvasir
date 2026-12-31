package io.github.luanfrombrazil.kvasir.note;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * The SyncTeX file the compiler leaves beside the PDF: which line of which .tex made each point
 * of the paper, and the way back. Positions are in PDF points, from the top left of the page.
 */
public final class SyncTex {

    /** @param file the name of the .tex, without its folder; the lines start at 1 */
    public record Source(String file, int line) {
    }

    /** A line of text on the paper; pages start at 0. */
    public record Area(int page, double x, double y, double width, double height) {
    }

    /** What was written at a point: its file, its line and where it starts. */
    private record Ink(int tag, int line, double x) {
    }

    /** A box with text in it, as wide and tall as the text takes. */
    private static final class Box {
        final int page;
        final boolean vertical;
        final double x;
        final double top;
        final double width;
        final double height;
        final Box parent;
        final int tag;
        final int line;
        final List<Ink> inks = new ArrayList<>();

        Box(int page, boolean vertical, double[] n, Box parent, int tag, int line) {
            this.page = page;
            this.vertical = vertical;
            this.parent = parent;
            this.tag = tag;
            this.line = line;
            x = n[2] >= 0 ? n[0] : n[0] + n[2];
            width = Math.abs(n[2]);
            top = n[1] - n[3];
            height = n[3] + n[4];
        }

        boolean isIn(Box other) {
            for (Box at = this; at != null; at = at.parent) {
                if (at == other) {
                    return true;
                }
            }
            return false;
        }

        double distance(double px, double py) {
            double dx = Math.max(0, Math.max(x - px, px - x - width));
            double dy = Math.max(0, Math.max(top - py, py - top - height));
            // A line is as wide as the page: what is above or below counts more than beside.
            return dx + 4 * dy;
        }
    }

    private static final Pattern RECORD = Pattern.compile("^([\\[(hvxkg$])(\\d+),(\\d+)(?:,-?\\d+)?:(-?\\d+),(-?\\d+)"
            + "(?::(-?\\d+)(?:,(-?\\d+),(-?\\d+))?)?$");
    private static final Pattern INPUT = Pattern.compile("^Input:(\\d+):(.+)$");
    /** TeX counts in sp, 65536 to its point, and 72.27 of those to the inch. */
    private static final double POINT = 72 / (72.27 * 65536);

    private final Map<Integer, String> files = new HashMap<>();
    /** The boxes of text of each page's body: headers and page numbers belong to no line of the note. */
    private final List<Box> lines = new ArrayList<>();

    private SyncTex() {
    }

    /** The one beside the PDF, when it was compiled with it. */
    public static Optional<SyncTex> beside(Path pdf) {
        Path file = pdf.resolveSibling(pdf.getFileName().toString().replaceFirst("\\.pdf$", "") + ".synctex.gz");
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new GZIPInputStream(Files.newInputStream(file)), StandardCharsets.UTF_8))) {
            return Optional.of(read(reader.lines().toList()));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    static SyncTex read(List<String> content) {
        SyncTex found = new SyncTex();
        int page = 0;
        List<Box> boxes = new ArrayList<>();
        Deque<Box> open = new ArrayDeque<>();
        for (String text : content) {
            char kind = text.isEmpty() ? ' ' : text.charAt(0);
            switch (kind) {
                case 'I' -> {
                    Matcher input = INPUT.matcher(text);
                    if (input.matches()) {
                        String path = input.group(2).replace('\\', '/');
                        found.files.put(Integer.parseInt(input.group(1)), path.substring(path.lastIndexOf('/') + 1));
                    }
                }
                case '{' -> {
                    page = Integer.parseInt(text.substring(1)) - 1;
                    boxes.clear();
                    open.clear();
                }
                case '}' -> found.keepBody(boxes);
                case ')', ']' -> open.poll();
                default -> {
                    Matcher record = RECORD.matcher(text);
                    if (!record.matches()) {
                        continue;
                    }
                    int tag = Integer.parseInt(record.group(2));
                    int line = Integer.parseInt(record.group(3));
                    double[] numbers = new double[5];
                    for (int i = 0; i < 5; i++) {
                        numbers[i] = record.group(4 + i) == null ? 0 : Double.parseDouble(record.group(4 + i)) * POINT;
                    }
                    if (kind == '(' || kind == '[') {
                        Box box = new Box(page, kind == '[', numbers, open.peek(), tag, line);
                        boxes.add(box);
                        open.push(box);
                    } else if (kind != 'h' && kind != 'v' && !open.isEmpty()) {
                        open.peek().inks.add(new Ink(tag, line, numbers[0]));
                    }
                }
            }
        }
        return found;
    }

    /** The body is the smallest column that still takes most of the page; the header and the number are out of it. */
    private void keepBody(List<Box> boxes) {
        double tallest = boxes.stream().filter(b -> b.vertical).mapToDouble(b -> b.height).max().orElse(0);
        Box body = boxes.stream().filter(b -> b.vertical && b.height > tallest / 2)
                .min(Comparator.comparingDouble(b -> b.height)).orElse(null);
        for (Box box : boxes) {
            // The space that fills the last line of a paragraph already counts as the next line of the note.
            double end = box.x + box.width - 0.5;
            if (box.inks.stream().anyMatch(i -> i.x() < end)) {
                box.inks.removeIf(i -> i.x() >= end);
            }
            if (!box.vertical && box.height > 0 && box.width > 0 && (body == null || box.isIn(body))) {
                lines.add(box);
            }
        }
    }

    /** The line of a .tex that made this point of the page, or the closest text to it. */
    public Optional<Source> source(int page, double x, double y) {
        Box closest = lines.stream().filter(b -> b.page == page && files.containsKey(b.tag))
                .min(Comparator.comparingDouble((Box b) -> b.distance(x, y))
                        .thenComparingDouble(b -> b.width * b.height)).orElse(null);
        if (closest == null) {
            return Optional.empty();
        }
        // The box says where its paragraph ended; what is written in it says the line itself.
        Ink ink = closest.inks.stream().filter(i -> files.containsKey(i.tag()))
                .min(Comparator.comparingDouble(i -> i.x() <= x ? x - i.x() : 3 * (i.x() - x))).orElse(null);
        return Optional.of(ink == null ? new Source(files.get(closest.tag), closest.line)
                : new Source(files.get(ink.tag()), ink.line()));
    }

    /** Where a line of the .tex is on the paper: the lines of text it is in, on the first page that has it. */
    public List<Area> areas(String file, int line) {
        // A line that writes nothing, such as a \begin, is where the next one that writes is.
        int nearest = lines.stream().flatMap(b -> b.inks.stream())
                .filter(i -> file.equals(files.get(i.tag()))).mapToInt(Ink::line).distinct().boxed()
                .min(Comparator.comparingInt((Integer l) -> l >= line ? l - line : 1000 + line - l)).orElse(-1);
        List<Box> boxes = lines.stream().filter(b -> b.inks.stream()
                .anyMatch(i -> i.line() == nearest && file.equals(files.get(i.tag())))).map(SyncTex::wholeLine).distinct().toList();
        int page = boxes.stream().mapToInt(b -> b.page).min().orElse(0);
        return boxes.stream().filter(b -> b.page == page)
                // A fraction is in the formula, which is already there.
                .filter(b -> boxes.stream().noneMatch(o -> o != b && b.isIn(o)))
                .map(b -> new Area(b.page, b.x, b.top, b.width, b.height)).toList();
    }

    /** A formula or a word in a box of its own is shown with the line of text around it. */
    private static Box wholeLine(Box box) {
        Box whole = box;
        for (Box at = box; at != null; at = at.parent) {
            if (!at.vertical && at.height > 0 && at.width > 0) {
                whole = at;
            } else if (at.vertical && at.height > 200) {
                break;
            }
        }
        return whole;
    }
}
