package io.github.luanfrombrazil.kvasir.bibliography;

import io.github.luanfrombrazil.kvasir.library.LibraryItem;
import io.github.luanfrombrazil.kvasir.library.LibraryScanner;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MissingDetailsTest {

    private static final Reference STEWART = new Reference("isbn-9788522112586", "Cálculo, vol. 1", "James Stewart",
            "Cengage", "2013", "9788522112586", null, false, false);
    private static final Reference STRANG = new Reference("isbn-9788522107445", "Álgebra Linear e suas Aplicações",
            "Gilbert Strang", "Cengage", "2010", "9788522107445", null, false, false);

    private static LibraryItem item(String title, String author, String publisher, String year, LibraryItem.Kind kind) {
        return new LibraryItem(Path.of("/b/x.pdf"), kind, LibraryItem.Format.PDF, title, author, publisher, year, 10,
                null, null);
    }

    @Test
    void fillsOnlyTheEmptyFields() throws Exception {
        List<String> asked = new ArrayList<>();
        LibraryItem mine = item("Cálculo vol 1", "Stewart", null, "2020", LibraryItem.Kind.BOOK);
        LibraryItem filled = MissingDetails.complete(mine, query -> {
            asked.add(query);
            return List.of(STRANG, STEWART);
        });
        assertEquals(List.of("Cálculo vol 1 Stewart"), asked);
        assertEquals("Stewart", filled.author(), "what the file says stays");
        assertEquals("2020", filled.year(), "what the file says stays");
        assertEquals("Cengage", filled.publisher());
        assertEquals(mine.title(), filled.title());
    }

    @Test
    void aTitleFromTheFileNameStillMatches() throws Exception {
        LibraryItem mine = item("calculo vol1 stewart", null, null, null, LibraryItem.Kind.BOOK);
        LibraryItem filled = MissingDetails.complete(mine, query -> List.of(STRANG, STEWART));
        assertEquals("James Stewart", filled.author());
        assertEquals("2013", filled.year());
    }

    @Test
    void anotherBookIsNotTaken() throws Exception {
        LibraryItem mine = item("Cálculo", "Thomas", null, null, LibraryItem.Kind.BOOK);
        assertEquals(mine, MissingDetails.complete(mine, query -> List.of(STEWART, STRANG)), "author differs");
        LibraryItem other = item("Física Básica", null, null, null, LibraryItem.Kind.BOOK);
        assertEquals(other, MissingDetails.complete(other, query -> List.of(STEWART, STRANG)));
    }

    @Test
    void completeOrSlidesAreNotSearched() throws Exception {
        BookSource never = query -> fail("searched " + query);
        LibraryItem full = item("Cálculo", "Stewart", "Cengage", "2013", LibraryItem.Kind.BOOK);
        assertSame(full, MissingDetails.complete(full, never));
        LibraryItem slides = item("Aula 1", null, null, null, LibraryItem.Kind.SLIDES);
        assertSame(slides, MissingDetails.complete(slides, never));
    }

    @Test
    void theCacheRemembersTheSearch() {
        Map<String, Object> cache = new LinkedHashMap<>();
        cache.put("x.pdf", new LinkedHashMap<>(Map.of("size", 5L, "modified", 7L)));
        assertFalse(LibraryScanner.searched(cache, "x.pdf"));
        LibraryScanner.remember(cache, "x.pdf", item("Cálculo", "James Stewart", "Cengage", "2013", LibraryItem.Kind.BOOK));
        assertTrue(LibraryScanner.searched(cache, "x.pdf"));
        Map<?, ?> entry = (Map<?, ?>) cache.get("x.pdf");
        assertEquals(5L, entry.get("size"));
        assertEquals("Cengage", entry.get("publisher"));
    }
}
