package io.github.luanfrombrazil.kvasir.library;

import io.github.luanfrombrazil.kvasir.reader.TestBooks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** The scan of the Biblioteca (N-13): a folder it cannot read, or a hidden one, does not stop it. */
class LibraryScannerTest {

    @TempDir
    Path library;

    @TempDir
    Path elsewhere;

    @Test
    void aFolderThatCannotBeReadLeavesTheBooksOfTheOthers() throws Exception {
        TestBooks.epub(library.resolve("antes.epub"), "Um");
        Path locked = Files.createDirectory(library.resolve("trancada"));
        TestBooks.epub(locked.resolve("dentro.epub"), "Um");
        TestBooks.epub(Files.createDirectory(library.resolve("zz")).resolve("depois.epub"), "Um");
        Map<String, Object> before = LibraryScanner.scan(library, Map.of()).cache();
        closed(locked, () -> {
            LibraryScanner.Scan scan = LibraryScanner.scan(library, before);
            assertEquals(List.of("antes.epub", "depois.epub"), names(scan));
            assertEquals(before.get("trancada/dentro.epub"), scan.cache().get("trancada/dentro.epub"),
                    "the date the book came in is lost while its folder cannot be read");
        });
    }

    @Test
    void aHiddenFolderIsNotGoneInto() throws Exception {
        TestBooks.epub(library.resolve("livro.epub"), "Um");
        Path hidden = Files.createDirectory(library.resolve(".Trash-1000"));
        TestBooks.epub(hidden.resolve("apagado.epub"), "Um");
        TestBooks.epub(library.resolve(".oculto.epub"), "Um");
        closed(hidden, () -> assertEquals(List.of("livro.epub"), names(LibraryScanner.scan(library, Map.of()))));
    }

    @Test
    void theBibliotecaItselfNotReadIsAnError() throws Exception {
        TestBooks.epub(library.resolve("livro.epub"), "Um");
        closed(library, () -> assertThrows(IOException.class, () -> LibraryScanner.scan(library, Map.of())));
    }

    @Test
    void aLinkToABookIsTheBook() throws Exception {
        assumeTrue(posix());
        Path book = TestBooks.epub(elsewhere.resolve("livro.epub"), "Um");
        Files.createSymbolicLink(library.resolve("atalho.epub"), book);
        Files.createSymbolicLink(library.resolve("quebrado.epub"), elsewhere.resolve("nao-existe.epub"));
        LibraryScanner.Scan scan = LibraryScanner.scan(library, Map.of());
        assertEquals(List.of("atalho.epub"), names(scan));
        assertTrue(scan.items().getFirst().added() > 0);
    }

    private interface Step {
        void run() throws Exception;
    }

    /** The step with that folder closed to reading, as one of another user is. */
    private static void closed(Path folder, Step step) throws Exception {
        assumeTrue(posix(), "the folders here have no permissions of POSIX");
        Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("---------"));
        try {
            assumeFalse(Files.isReadable(folder), "whoever runs the tests reads every folder");
            step.run();
        } finally {
            Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwx------"));
        }
    }

    private static boolean posix() {
        return FileSystems.getDefault().supportedFileAttributeViews().contains("posix");
    }

    private static List<String> names(LibraryScanner.Scan scan) {
        return scan.items().stream().map(item -> item.file().getFileName().toString()).sorted().toList();
    }

    @Test
    void aPageThatUnzipsPastWhatAPageMayHaveIsLeftOutOfTheCount(@TempDir Path folder) throws Exception {
        TestBooks.chapters(folder.resolve("livro.epub"), "<p>" + "palavra ".repeat(3000) + "</p>");
        int pages = LibraryScanner.scan(folder, Map.of()).items().getFirst().pages();
        Files.delete(folder.resolve("livro.epub"));
        // A few hundred kilobytes in the zip that unzip into more than 64 MB.
        TestBooks.chapters(folder.resolve("livro.epub"), "<p>" + "palavra ".repeat(3000) + "</p>",
                "<p>" + "a ".repeat(34_000_000) + "</p>");

        assertEquals(pages, LibraryScanner.scan(folder, Map.of()).items().getFirst().pages());
    }
}
