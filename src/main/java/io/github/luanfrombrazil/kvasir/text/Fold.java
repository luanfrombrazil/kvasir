package io.github.luanfrombrazil.kvasir.text;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Text without accents, for searches and names that ignore them: "calculo" finds Cálculo.
 * Depends on nothing, so any module can use it.
 */
public final class Fold {

    private static final Pattern MARKS = Pattern.compile("\\p{M}");

    private Fold() {
    }

    /** Without accents and in lower case: "Laboratório" gives "laboratorio". */
    public static String plain(String text) {
        return accents(text).toLowerCase(Locale.ROOT);
    }

    /** Without accents, keeping the case: "Cálculo" gives "Calculo". */
    public static String accents(String text) {
        return MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
    }
}
