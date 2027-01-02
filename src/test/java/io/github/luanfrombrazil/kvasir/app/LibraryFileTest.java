package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.mcp.ProposedCard;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LibraryFileTest {

    @TempDir
    Path library;

    @Test
    void aWorkOutsideTheBibliotecaNamesNoFileEvenWithAColonInItsTitle() {
        // On Windows a colon cannot be in a path: reading the title as one made the whole track fail to open.
        assertEquals(Optional.empty(),
                NoteController.libraryFile(library, ProposedCard.OUTSIDE + "Java: Como Programar"));
        assertEquals(Optional.empty(), NoteController.libraryFile(library,
                ProposedCard.OUTSIDE + "Redes de Computadores e a Internet: Uma Abordagem Top-Down"));
    }

    @Test
    void aWorkInTheBibliotecaIsItsFileWhileTheFileIsThere() throws IOException {
        Path book = Files.createDirectories(library.resolve("Livros")).resolve("calculo.pdf");
        assertEquals(Optional.empty(), NoteController.libraryFile(library, "Livros/calculo.pdf"));
        Files.writeString(book, "");
        assertEquals(Optional.of(library.resolve("Livros/calculo.pdf")),
                NoteController.libraryFile(library, "Livros/calculo.pdf"));
        assertEquals(Optional.empty(), NoteController.libraryFile(null, "Livros/calculo.pdf"));
    }
}
