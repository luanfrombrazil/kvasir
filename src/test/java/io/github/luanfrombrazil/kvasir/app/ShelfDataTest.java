package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.library.LibraryItem;
import io.github.luanfrombrazil.kvasir.library.LibraryScanner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Páginas, Idioma and Adicionado em of the panel of a document on the shelf. */
class ShelfDataTest {

    @TempDir
    Path library;

    @Test
    void anEpubGetsPagesFromTheLengthOfItsTextAndItsLanguage() throws Exception {
        // 6000 letters of text in two chapters, besides the markup and a style that do not count.
        epub(library.resolve("livro.epub"), "a".repeat(2500), "b".repeat(3500));
        LibraryItem item = LibraryScanner.scan(library, Map.of()).items().getFirst();
        assertEquals(3, item.pages());
        assertEquals("en", item.language());
    }

    @Test
    void theDayAFileCameInStaysWhenTheFileChanges() throws Exception {
        Path file = epub(library.resolve("livro.epub"), "texto", "mais");
        var first = LibraryScanner.scan(library, Map.of());
        long added = first.items().getFirst().added();
        assertTrue(added > 0);
        Map<String, Object> cache = new HashMap<>(first.cache());
        @SuppressWarnings("unchecked")
        Map<String, Object> entry = new HashMap<>((Map<String, Object>) cache.get("livro.epub"));
        entry.put("added", 1234L);
        cache.put("livro.epub", entry);
        epub(file, "outro texto, maior", "mais");
        assertEquals(1234L, LibraryScanner.scan(library, cache).items().getFirst().added());
    }

    @Test
    void aWorkWithNoFileIsAGhostBookWithItsCards() throws Exception {
        try (io.github.luanfrombrazil.kvasir.vault.Vault vault = io.github.luanfrombrazil.kvasir.vault.Vault.open(library.resolve("acervo"))) {
            var track = vault.createTrack("Cálculo");
            var limits = vault.createCard(track, null, "Limites");
            var series = vault.createCard(track, null, "Séries");
            for (var card : java.util.List.of(limits, series)) {
                var works = new io.github.luanfrombrazil.kvasir.property.BibliographyProperty();
                works.add(new io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work(
                        io.github.luanfrombrazil.kvasir.mcp.ProposedCard.OUTSIDE + "Cálculo", "Cálculo", "James Stewart", true));
                card.properties().add(works);
            }
            var ghosts = ShelfBridge.missing(java.util.List.of(), vault.tracks());
            assertEquals(1, ghosts.size());
            assertTrue(ghosts.getFirst().ghost());
            assertEquals("James Stewart", ghosts.getFirst().author());
            assertEquals(java.util.List.of("Limites", "Séries"), ghosts.getFirst().linkedCards());
        }
    }

    @Test
    void theLanguageIsShownByItsNameInPortuguese() {
        assertEquals("Português", ShelfBridge.language("pt-BR"));
        assertEquals("Inglês", ShelfBridge.language("en"));
        assertEquals("Espanhol", ShelfBridge.language("es_ES"));
        assertEquals("xx", ShelfBridge.language("xx"));
        assertNull(ShelfBridge.language(" "));
    }

    private static Path epub(Path file, String one, String two) throws Exception {
        try (OutputStream out = Files.newOutputStream(file); ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "META-INF/container.xml", """
                    <?xml version="1.0"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                    </container>""");
            put(zip, "OEBPS/content.opf", """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title>Livro</dc:title><dc:language>en</dc:language>
                      </metadata>
                      <manifest><item id="c1" href="text/c1.xhtml" media-type="application/xhtml+xml"/>
                        <item id="c2" href="text/c%202.xhtml" media-type="application/xhtml+xml"/></manifest>
                      <spine><itemref idref="c1"/><itemref idref="c2"/></spine>
                    </package>""");
            put(zip, "OEBPS/text/c1.xhtml", "<html><head><style>p { color: red; }</style></head><body><p>"
                    + one + "</p></body></html>");
            put(zip, "OEBPS/text/c 2.xhtml", "<html><body><div><p>" + two + "</p></div></body></html>");
        }
        return file;
    }

    private static void put(ZipOutputStream zip, String name, String text) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
