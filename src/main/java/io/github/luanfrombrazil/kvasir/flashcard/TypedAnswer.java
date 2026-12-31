package io.github.luanfrombrazil.kvasir.flashcard;

import java.util.ArrayList;
import java.util.List;

/** The comparison of Digitar a resposta, letter by letter: what matched, what was missing, what was too much. */
public final class TypedAnswer {

    public enum Kind { SAME, MISSING, EXTRA }

    public record Piece(String text, Kind kind) {
    }

    private TypedAnswer() {
    }

    /** Whether what was typed is the answer, apart from case and the spaces around. */
    public static boolean right(String typed, String expected) {
        return normal(typed).equalsIgnoreCase(normal(expected));
    }

    private static String normal(String text) {
        return text == null ? "" : text.strip().replaceAll("\\s+", " ");
    }

    /** The answer, with each letter marked as typed right, missing, or typed too much. */
    public static List<Piece> compare(String typed, String expected) {
        String a = normal(typed);
        String b = normal(expected);
        int[][] lcs = new int[a.length() + 1][b.length() + 1];
        for (int i = a.length() - 1; i >= 0; i--) {
            for (int j = b.length() - 1; j >= 0; j--) {
                lcs[i][j] = Character.toLowerCase(a.charAt(i)) == Character.toLowerCase(b.charAt(j))
                        ? lcs[i + 1][j + 1] + 1 : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
            }
        }
        List<Piece> pieces = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < a.length() || j < b.length()) {
            if (i < a.length() && j < b.length()
                    && Character.toLowerCase(a.charAt(i)) == Character.toLowerCase(b.charAt(j))) {
                add(pieces, String.valueOf(b.charAt(j)), Kind.SAME);
                i++;
                j++;
            } else if (j < b.length() && (i == a.length() || lcs[i][j + 1] >= lcs[i + 1][j])) {
                add(pieces, String.valueOf(b.charAt(j)), Kind.MISSING);
                j++;
            } else {
                add(pieces, String.valueOf(a.charAt(i)), Kind.EXTRA);
                i++;
            }
        }
        return pieces;
    }

    private static void add(List<Piece> pieces, String text, Kind kind) {
        if (!pieces.isEmpty() && pieces.getLast().kind() == kind) {
            Piece last = pieces.removeLast();
            pieces.add(new Piece(last.text() + text, kind));
        } else {
            pieces.add(new Piece(text, kind));
        }
    }
}
