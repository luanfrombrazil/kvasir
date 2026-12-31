package io.github.luanfrombrazil.kvasir.note;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NoteLinksTest {

    @Test
    void readsEveryLinkOutsideComments() {
        String text = "Ver \\nota{calculo-i}{Cálculo I} e \\nota{trilha/limites}{limites}.\n"
                + "% \\nota{escondida}{não}\n"
                + "100\\% certo \\nota{estatistica}{Estatística}";
        assertEquals(Set.of("calculo-i", "trilha/limites", "estatistica"), NoteLinks.names(text));
    }

    @Test
    void aNoteWithoutLinksHasNone() {
        assertTrue(NoteLinks.names("\\section{Ideia}\nTexto.").isEmpty());
    }

    @Test
    void theNoteDefinesTheCommandWhenThePreambleDoesNot() {
        String file = NoteDocument.compose("\\documentclass{article}\n", "T", NoteDocument.EMPTY_SOURCE);
        assertTrue(file.contains(NoteLinks.FALLBACK_DEFINITION));
    }
}
