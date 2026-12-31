package io.github.luanfrombrazil.kvasir.note;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The .md notes: what the app reads from them and the HTML of their paper (4.5). */
class MarkdownTest {

    private static final String NOTE = """
            Introdução com [[Limites]] e [[Derivadas|a derivada]].

            ## Definição

            Seja $f(x) = x^2$ e $5 não é fórmula.

            $$
            \\int_0^1 x\\,dx
            $$

            ```
            # não é título [[Nada]]
            ```

            ### Exemplos ###

            - [ ] Fazer a lista
            - texto com `[[código]]` e [@stewart, p. 3; @apostol]
            """;

    @Test
    void readsHeadingsLinksAndCitationsOutsideCode() {
        assertEquals(List.of("Definição", "Exemplos"), MarkdownText.headings(NOTE));
        assertEquals(Set.of("Limites", "Derivadas"), MarkdownText.links(NOTE));
        assertEquals(List.of("stewart", "apostol"), List.copyOf(MarkdownText.cited(NOTE)));
    }

    @Test
    void theFormatComesFromTheExtension() {
        assertEquals(NoteFormat.MD, NoteFormat.of("a/Limites.md"));
        assertEquals(NoteFormat.TEX, NoteFormat.of("Limites.tex"));
        assertEquals("a/Limites", NoteFormat.stem("a/Limites.md"));
        assertEquals("a/Limites", NoteFormat.stem("a/Limites.tex"));
        assertEquals(Set.of("Limites"), NoteFormat.MD.links("[[Limites]]"));
        assertEquals(Set.of("Limites"), NoteFormat.TEX.links("\\nota{Limites}{os limites}"));
        assertEquals("", NoteFormat.MD.template("\\documentclass{article}", "Limites"));
    }

    @Test
    void everyBlockKeepsItsLine() {
        String html = MarkdownRenderer.body(NOTE);
        assertTrue(html.contains("<h2 data-line=\"2\">Definição</h2>"), html);
        // The formula of three lines keeps the numbering of what comes after it.
        assertTrue(html.contains("<h3 data-line=\"14\">Exemplos</h3>"), html);
        assertTrue(html.contains("<span class=\"math inline\">f(x) = x^2</span>"), html);
        assertTrue(html.contains("$5 não é fórmula"), html);
        assertTrue(html.contains("<span class=\"math display\">\\int_0^1 x\\,dx</span>"), html);
    }

    @Test
    void aFormulaClosedOnItsLineWithTextAfterItLeavesTheNextLinesAlone() {
        String html = MarkdownRenderer.body("$$x^2$$ é a área.\n\nSegundo parágrafo.\n\n$$\ny\n$$\n");
        assertTrue(html.contains("<span class=\"math display\">x^2</span> é a área."), html);
        assertTrue(html.contains("<p data-line=\"2\">Segundo parágrafo.</p>"), html);
        assertTrue(html.contains("<span class=\"math display\">y</span>"), html);
    }

    @Test
    void referencesBecomeLinksButNotInCode() {
        String html = MarkdownRenderer.body(NOTE);
        assertTrue(html.contains("href=\"note:Limites\">Limites</a>"), html);
        assertTrue(html.contains("href=\"note:Derivadas\">a derivada</a>"), html);
        assertTrue(html.contains("<code>[[código]]</code>"), html);
        assertTrue(html.contains("# não é título [[Nada]]"), html);
        assertTrue(html.contains("type=\"checkbox\""), html);
    }

    @Test
    void mathKeepsItsUnderscoresAwayFromTheMarkdown() {
        String html = MarkdownRenderer.body("Seja $a_1 + b_2$ e *ênfase*.");
        assertTrue(html.contains("<span class=\"math inline\">a_1 + b_2</span>"), html);
        assertTrue(html.contains("<em>ênfase</em>"), html);
        List<String> formulas = new ArrayList<>();
        assertFalse(MarkdownRenderer.prepare("custa $5 e $6", formulas).contains("\u0002"));
    }

    @Test
    void katexIsCopiedOnceToTheCache(@TempDir Path cache) throws Exception {
        assertTrue(MarkdownPage.installKatex(cache));
        Path home = cache.resolve(MarkdownPage.KATEX_VERSION);
        assertTrue(Files.size(home.resolve("katex.min.js")) > 100_000);
        try (var fonts = Files.list(home.resolve("fonts"))) {
            assertTrue(fonts.count() > 10);
        }
        String page = MarkdownPage.html("Limites", "<p>x</p>", cache, cache);
        assertTrue(page.contains("katex.min.js") && page.contains("<h1 class=\"note-title\">Limites</h1>"));
        assertEquals("\"a\\\"b\\nc\"", MarkdownPage.jsString("a\"b\nc"));
    }
}
