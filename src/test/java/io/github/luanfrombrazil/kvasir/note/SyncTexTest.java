package io.github.luanfrombrazil.kvasir.note;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Compiles a note with the real program and goes from the paper to the text and back. */
class SyncTexTest {

    private static final String NOTE = """
            \\begin{document}
            \\maketitle

            \\section{Ideia}
            Numa função de várias variáveis, derivamos em relação a
            uma delas e tratamos as outras como constantes.

            \\[ \\frac{dy}{dx} = -\\frac{F_x}{F_y} \\]
            Ver também a regra da cadeia.

            \\begin{itemize}
              \\item Esqueci de manter $y$ constante.
              \\item Sinal trocado.
            \\end{itemize}
            \\newpage
            Outra página.
            \\end{document}""";

    @TempDir
    Path folder;

    static boolean hasTectonic() {
        return TectonicCompiler.find().isPresent();
    }

    @Test
    @EnabledIf("hasTectonic")
    void everyLineWithTextIsFoundOnThePaperAndLeadsBackToItself() throws Exception {
        String file = NoteDocument.compose("\\documentclass{article}\n", "Derivadas", NOTE);
        Path tex = folder.resolve("derivadas.tex");
        Files.writeString(tex, file);
        TectonicCompiler.Result result = TectonicCompiler.find().orElseThrow().compile(tex, folder.resolve("saida"));
        assertTrue(result.succeeded(), result.log());
        SyncTex map = SyncTex.beside(result.pdf()).orElseThrow();
        int header = NoteDocument.headerLines(Files.readString(TectonicCompiler.textOf(result.pdf())));
        assertEquals("\\begin{document}", file.split("\n")[header]);
        for (int line : new int[]{4, 5, 6, 8, 9, 12, 13, 16}) {
            List<SyncTex.Area> areas = map.areas("derivadas.tex", header + line);
            assertTrue(!areas.isEmpty(), "line " + line + " is not on the paper");
            SyncTex.Area area = areas.getLast();
            assertEquals(line == 16 ? 1 : 0, area.page(), "page of line " + line);
            SyncTex.Source back = map.source(area.page(), area.x() + 12, area.y() + area.height() / 2).orElseThrow();
            assertEquals(new SyncTex.Source("derivadas.tex", header + line), back);
        }
    }

    @Test
    void aLineIsFollowedWhenTheTextAroundItChanges() {
        List<String> before = List.of("a", "b", "c", "d");
        assertEquals(4, TexEdits.sameLine(before, 2, List.of("novo", "novo", "a", "b", "c", "d")));
        assertEquals(2, TexEdits.sameLine(before, 2, List.of("a", "b", "reescrita", "d")));
        assertEquals(0, TexEdits.sameLine(before, 3, List.of("x")));
    }
}
