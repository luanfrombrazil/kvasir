package io.github.luanfrombrazil.kvasir.note;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NoteSectionsTest {

    @Test
    void readsHeadingsOfAnyLevelOutsideComments() {
        String text = "\\section{Ideia}\ntexto\n\\subsection*{Derivação {implícita}}\n% \\section{Rascunho}\n\\chapter{Exercícios}";
        assertEquals(List.of("Ideia", "Derivação {implícita}", "Exercícios"), NoteSections.titles(text));
    }
}
