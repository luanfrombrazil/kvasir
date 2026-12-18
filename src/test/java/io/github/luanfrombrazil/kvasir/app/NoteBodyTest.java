package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.graph.view.data.About;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The note's text as the expanded Nota shows it. */
class NoteBodyTest {

    @Test
    void headingsParagraphsBulletsAndFormulas() {
        String tex = """
                \\documentclass{article}
                \\begin{document}
                A regra da \\textbf{cadeia} deriva a composta, % um comentário
                como em \\nota{derivadas}{Derivadas} e \\cite{stewart, apostol}.

                \\[ (f \\circ g)'(x) = f'(g(x))\\,g'(x) \\]

                \\section*{Exemplo}
                \\begin{itemize}
                  \\item $f(u) = \\sin u$
                  \\item custa \\$5 e 10\\%
                \\end{itemize}
                \\begin{align}
                  a &= b \\\\
                  c &= d
                \\end{align}
                \\end{document}
                """;
        List<About.Block> blocks = NoteBody.parse(tex);
        assertEquals(List.of(
                new About.Block(About.Kind.PARAGRAPH, "A regra da cadeia deriva a composta, como em Derivadas e [stewart,apostol]."),
                new About.Block(About.Kind.FORMULA, "(f ∘ g)'(x) = f'(g(x)) g'(x)"),
                new About.Block(About.Kind.HEADING, "Exemplo"),
                new About.Block(About.Kind.BULLET, "f(u) = sen u"),
                new About.Block(About.Kind.BULLET, "custa $5 e 10%"),
                new About.Block(About.Kind.FORMULA, "a = b c = d")), blocks);
    }

    @Test
    void formulasAreReadAsSigns() {
        assertEquals("(a+b)/2 + √x ≤ x²", NoteBody.math("\\frac{a+b}{2} + \\sqrt{x} \\le x^2"));
        assertEquals("lim x → ∞ 1/x = 0", NoteBody.math("\\lim_{x \\to \\infty} \\frac{1}{x} = 0"));
    }

    @Test
    void aNoteWithoutTheDocumentIsReadWhole() {
        assertEquals(List.of(new About.Block(About.Kind.PARAGRAPH, "Só texto.")), NoteBody.parse("Só texto.\n"));
        assertEquals(List.of(), NoteBody.parse(null));
    }
}
