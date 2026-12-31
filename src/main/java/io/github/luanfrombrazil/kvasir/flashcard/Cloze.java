package io.github.luanfrombrazil.kvasir.flashcard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The text of a Lacuna (2.3.3): each {trecho} is a gap, numbered from 1 in the order of the text,
 * and each gap is a question, named by its own text. An empty {} is not a gap.
 */
public final class Cloze {

    private static final Pattern GAP = Pattern.compile("\\{([^{}]+)}");

    /** A piece of the shown text; marked when it is the asked gap. */
    public record Piece(String text, boolean marked) {
    }

    private Cloze() {
    }

    /** How many gaps the text has. */
    public static int count(String text) {
        if (text == null) {
            return 0;
        }
        int count = 0;
        Matcher matcher = GAP.matcher(text);
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    /**
     * The name of each gap's question, in the order of the text: "c:" and its text, so that a gap put in or
     * taken out before it leaves it its own schedule. The same text again is "c2:", "c3:"... A gap whose text
     * is changed is another question.
     */
    public static List<String> keys(String text) {
        List<String> keys = new ArrayList<>();
        if (text == null) {
            return keys;
        }
        Map<String, Integer> seen = new HashMap<>();
        Matcher matcher = GAP.matcher(text);
        while (matcher.find()) {
            int times = seen.merge(matcher.group(1), 1, Integer::sum);
            keys.add("c" + (times == 1 ? "" : times) + ":" + matcher.group(1));
        }
        return keys;
    }

    /** The question of gap n: it as [...], the other gaps with their text. */
    public static List<Piece> question(String text, int n) {
        return pieces(text, n, false);
    }

    /** The answer of gap n: every gap with its text, gap n marked. */
    public static List<Piece> answer(String text, int n) {
        return pieces(text, n, true);
    }

    /** The pieces as one plain text. */
    public static String plain(List<Piece> pieces) {
        StringBuilder text = new StringBuilder();
        pieces.forEach(p -> text.append(p.text()));
        return text.toString();
    }

    /** The text with the braces taken away, as it reads. */
    public static String unmarked(String text) {
        return text == null ? "" : GAP.matcher(text).replaceAll("$1");
    }

    /**
     * Typing { over a selection wraps it (2.3.3): the text with the braces around [start, end).
     * With nothing selected, it is the text with { at the caret.
     */
    public static String wrap(String text, int start, int end) {
        String value = text == null ? "" : text;
        int from = Math.max(0, Math.min(start, end));
        int to = Math.min(value.length(), Math.max(start, end));
        if (from == to) {
            return value.substring(0, from) + "{" + value.substring(from);
        }
        return value.substring(0, from) + "{" + value.substring(from, to) + "}" + value.substring(to);
    }

    private static List<Piece> pieces(String text, int n, boolean answered) {
        List<Piece> pieces = new ArrayList<>();
        if (text == null) {
            return pieces;
        }
        Matcher matcher = GAP.matcher(text);
        int at = 0;
        int number = 0;
        while (matcher.find()) {
            number++;
            if (matcher.start() > at) {
                pieces.add(new Piece(text.substring(at, matcher.start()), false));
            }
            boolean asked = number == n;
            pieces.add(new Piece(asked && !answered ? "[...]" : matcher.group(1), asked));
            at = matcher.end();
        }
        if (at < text.length()) {
            pieces.add(new Piece(text.substring(at), false));
        }
        return pieces;
    }
}
