package io.github.luanfrombrazil.kvasir.bibliography;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BibliographyFilesTest {

    private static final Reference STEWART = new Reference("isbn-9788522112586", "Cálculo & Séries", "James Stewart; Outra Pessoa",
            "Cengage", "2013", "9788522112586", null, false, false);

    @Test
    void theFileKeepsWhatTheUserWroteAndKnowsItsWorks() {
        String mine = "% minhas\n@article{meu1990, title = \"Nota {A}\", year = 1990}\n";
        BibFile bib = new BibFile(mine);
        assertEquals("Nota {A}", bib.entry("meu1990").orElseThrow().field("title"));
        assertEquals("1990", bib.entry("meu1990").orElseThrow().field("year"));
        assertTrue(bib.keyOf(STEWART).isEmpty());
        bib.add("stewart2013", STEWART);
        assertEquals("stewart2013", bib.keyOf(STEWART).orElseThrow());
        assertEquals("James Stewart, Outra Pessoa. \\emph{Cálculo \\& Séries}. Cengage, 2013.",
                BibFile.line(bib.entry("stewart2013").orElseThrow()));
        BibFile again = new BibFile(BibFile.write("stewart2013", STEWART));
        assertEquals("Cálculo \\& Séries", again.entry("stewart2013").orElseThrow().field("title"));
        assertEquals("stewart2013", again.keyOf(STEWART).orElseThrow());
    }

    @Test
    void theAnswersOfTheSitesBecomeWorks() {
        List<Reference> books = OnlineBooks.fromOpenLibrary("""
                {"numFound":1,"docs":[{"author_name":["James Stewart"],"first_publish_year":2014,"isbn":["8522112584","9788522112586"],
                "publisher":["CENGAGE LEARNING NACIONAL"],"title":"Cálculo - Volume 1"}]}""", null);
        assertEquals("9788522112586", books.getFirst().isbn());
        assertEquals("James Stewart · CENGAGE LEARNING NACIONAL · 2014", books.getFirst().about());
        assertTrue(books.getFirst().sameAs(STEWART));
        Reference article = OnlineBooks.fromCrossref("""
                {"status":"ok","message":{"publisher":"ACM","title":["Time, clocks"],"author":[{"given":"Leslie","family":"Lamport"}],
                "container-title":["Communications"],"DOI":"10.1145\\/359545.359563","type":"journal-article",
                "issued":{"date-parts":[[1978,7]]}}}""").getFirst();
        assertEquals("10.1145/359545.359563", article.doi());
        assertEquals("Leslie Lamport · Communications · 1978", article.about());
        assertTrue(article.article());
        assertEquals("doi-10-1145-359545-359563", article.id());
        assertEquals("9788522112586", OnlineBooks.isbn("ISBN 978-85-221-1258-6"));
        assertNull(OnlineBooks.isbn("Cálculo 2013"));
        assertTrue(STEWART.matches("978-85-221-1258-6") && STEWART.matches("calculo stew") && !STEWART.matches("strang"));
    }
}
