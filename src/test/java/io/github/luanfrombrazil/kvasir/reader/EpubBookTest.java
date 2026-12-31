package io.github.luanfrombrazil.kvasir.reader;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EpubBookTest {

    private static List<EpubBook.Block> blocks(String body) throws IOException {
        return EpubBook.blocks("<html xmlns=\"http://www.w3.org/1999/xhtml\"><body>" + body + "</body></html>");
    }

    @Test
    void theNamedCharactersOfHtmlAreRead() throws IOException {
        List<EpubBook.Block> read = EpubBook.blocks("<!DOCTYPE html><html xmlns=\"http://www.w3.org/1999/xhtml\"><body>"
                + "<p>Caf&eacute; &mdash; p&atilde;o&nbsp;&amp; leite</p></body></html>");
        assertEquals(List.of(new EpubBook.Block(0, "Café — pão & leite")), read);
    }

    @Test
    void aChapterWithNamedCharactersKeepsItsPlace(@TempDir Path folder) throws Exception {
        Path book = TestBooks.chapters(folder.resolve("livro.epub"), "<h1>Um</h1><p>Primeiro&nbsp;capítulo</p>",
                "<h1>Dois</h1><p>Segundo capítulo</p>");
        assertEquals(List.of("Um", "Dois"), EpubBook.read(book).stream().map(EpubBook.Chapter::title).toList());
    }

    @Test
    void inlineElementsInsideADivStayInOneParagraph() throws IOException {
        assertEquals(List.of(new EpubBook.Block(0,
                        "O fragilista acredita no delírio soviético de Harvard, a superestimação do que se sabe.")),
                blocks("<div class=\"txt\">O fragilista acredita no <a href=\"#n1\">delírio</a> "
                        + "<span class=\"i\">soviético de Harvard</span>, a superestimação do que se sabe.</div>"));
    }

    @Test
    void aParagraphWithABlockInsideIsSplitOnlyWhereTheBlockIs() throws IOException {
        assertEquals(List.of(new EpubBook.Block(0, "O que ele não vê, e por quê."),
                        new EpubBook.Block(0, "Um bloco no meio."),
                        new EpubBook.Block(0, "O resto da frase.")),
                blocks("<p>O que <i>ele</i> não vê, e <em>por quê</em>.<div>Um bloco no meio.</div>O resto da frase.</p>"));
    }

    @Test
    void headingsParagraphsAndTwoBreaksStartNewBlocks() throws IOException {
        assertEquals(List.of(new EpubBook.Block(1, "Capítulo 1"),
                        new EpubBook.Block(0, "Primeira linha segunda linha"),
                        new EpubBook.Block(0, "Depois de duas quebras"),
                        new EpubBook.Block(0, "Outro parágrafo")),
                blocks("<h1>Capítulo <span>1</span></h1><div>Primeira linha<br/>segunda linha<br/><br/>Depois de duas quebras"
                        + "<p>Outro <b>parágrafo</b></p></div>"));
    }

    private static final String LONG = "Você está numa agência dos correios para enviar um presente, um pacote repleto de taças de "
            + "champanhe, a um primo que mora na Sibéria, e estampa nele a palavra frágil, em letras vermelhas e garrafais.";

    private static List<String> outline(List<EpubBook.Block> blocks) {
        return blocks.stream().map(b -> b.role() + " " + b.label() + "|" + b.title()).toList();
    }

    @Test
    void titlesMarkedOnlyWithAClassAreFound() throws IOException {
        // As in many books converted from others: the names and the styles of the classes are all there is.
        assertEquals(List.of("CHAPTER 1|Entre Dâmocles e Hidra", "SUMMARY |Cortem minha cabeça — Como malhar em Dubai",
                        "SECTION |METADE DA VIDA", "BODY |" + LONG, "SUBSECTION |Sobre nomear", "BODY |" + LONG),
                outline(EpubBook.blocks("<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><style>.big { font-size: 1.8em } "
                        + ".it { font-style: italic }</style></head><body><div class=\"box\"><p class=\"big\">1. Entre Dâmocles e Hidra</p>"
                        + "<p class=\"it\">Cortem minha cabeça — Como malhar em Dubai</p><p class=\"heading_s1\">METADE DA VIDA</p>"
                        + "<p class=\"txt\">" + LONG + "</p><p class=\"heading_s3 it\">Sobre nomear</p><p class=\"txt\">" + LONG
                        + "</p></div></body></html>")));
    }

    @Test
    void epubTypesNameThePartsOfAChapter() throws IOException {
        assertEquals(List.of("KICKER |Capítulo 3", "CHAPTER |A regra da cadeia", "SECTION |Uma introdução",
                        "EPIGRAPH |Tudo muda.", "BODY |" + LONG),
                outline(EpubBook.blocks("<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\"><body>"
                        + "<section epub:type=\"chapter\"><p>Capítulo 3</p><p epub:type=\"title\">A regra da cadeia</p>"
                        + "<p role=\"doc-subtitle\">Uma introdução</p><blockquote epub:type=\"epigraph\"><p>Tudo muda.</p></blockquote>"
                        + "<p>" + LONG + "</p></section></body></html>")));
    }

    @Test
    void withNoMarkAtAllTheTableOfContentsTells() throws IOException {
        assertEquals(List.of("CHAPTER |O gato e a máquina", "BODY |" + LONG, "BODY |Uma frase curta", "SECTION |Os estressores",
                        "BODY |" + LONG),
                outline(EpubBook.blocks("<html xmlns=\"http://www.w3.org/1999/xhtml\"><body><p>O gato e a máquina</p><p>" + LONG
                                + "</p><p>Uma frase curta</p><p>Os estressores</p><p>" + LONG + "</p></body></html>",
                        new EpubStructure.Label("O Gato e a Máquina", 1), new EpubStructure.Label("Os estressores", 2))));
    }

    @Test
    void aPartKeepsItsNameApartFromItsTitle() throws IOException {
        assertEquals(List.of("PART Livro I|O antifrágil: uma introdução", "BODY |" + LONG),
                outline(blocks("<h1><span>Livro I<br/></span>O antifrágil: uma introdução</h1><p>" + LONG + "</p>")));
    }

    @Test
    void ordinaryTextStaysText() throws IOException {
        assertEquals(List.of("BODY |" + LONG, "BODY |Como?", "BODY |— Não sei.", "BODY |Três itens", "BODY |1984 foi um bom ano."),
                outline(blocks("<p>" + LONG + "</p><p>Como?</p><p>— Não sei.</p><ul><li>Três itens</li></ul><p>1984 foi um bom ano.</p>")));
    }

    /** The text of each row, its cells apart, with the columns a cell takes when more than one. */
    private static List<String> rows(EpubBook.Page page) {
        EpubTable table = page.tables().getFirst();
        List<String> rows = new java.util.ArrayList<>();
        for (int row = 0; row < table.rows(); row++) {
            int at = row;
            rows.add(table.cells().stream().filter(c -> c.row() == at).map(c -> {
                StringBuilder text = new StringBuilder();
                c.pieces().forEach(p -> text.append(page.blocks().get(p.block()).text(), p.from(), p.to()));
                return text + (c.columns() > 1 ? "×" + c.columns() : "");
            }).collect(java.util.stream.Collectors.joining(" | ")));
        }
        return rows;
    }

    private static EpubBook.Page page(String head, String body) throws IOException {
        return EpubBook.page("<html xmlns=\"http://www.w3.org/1999/xhtml\"><head>" + head + "</head><body>" + body + "</body></html>");
    }

    @Test
    void aTableKeepsItsRowsItsTitleAndItsNotes() throws IOException {
        EpubBook.Page page = page("", "<p>" + LONG + "</p><div>TABELA 1 • A TRÍADE</div><table><tbody>"
                + "<tr><td/><td>FRÁGIL</td><td>ANTIFRÁGIL</td></tr>"
                + "<tr><td><i>Mitologia</i></td><td>espada de <b>Dâmocles</b></td><td>Hidra*</td></tr>"
                + "<tr><td>Empresas</td><td/><td>Vale do Silício</td></tr></tbody></table><p>* A serpente.</p><p>" + LONG + "</p>");
        assertEquals(List.of(" | FRÁGIL | ANTIFRÁGIL", "Mitologia | espada de Dâmocles | Hidra*", "Empresas |  | Vale do Silício"), rows(page));
        EpubTable table = page.tables().getFirst();
        assertEquals(1, table.headerRows());
        assertEquals(List.of(false, true), table.cells().get(4).pieces().stream().map(EpubTable.Piece::bold).toList());
        assertEquals(true, table.cells().get(3).pieces().getFirst().italic());
        assertEquals(EpubBook.Role.CAPTION, page.blocks().get(table.first() - 1).role());
        assertEquals(EpubBook.Role.NOTE, page.blocks().get(table.last()).role());
        assertEquals(EpubBook.Role.BODY, page.blocks().getLast().role());
    }

    @Test
    void powersAndNoteCallsInsideATableKeepItATable() throws IOException {
        EpubBook.Page page = page("", "<table><tr><th>Grandeza</th><th>Unidade</th></tr>"
                + "<tr><td>Área<sup>1</sup></td><td>m<sup>2</sup></td></tr>"
                + "<tr><td>Água</td><td>H<sub>2</sub>O</td></tr></table><p>" + LONG + "</p>");
        assertEquals(List.of("Grandeza | Unidade", "Área¹ | m²", "Água | H₂O"), rows(page));
    }

    @Test
    void boxesShownAsATableAreATable() throws IOException {
        EpubBook.Page page = page("<style>.t { display: table } .r { display: table-row } .c { display: table-cell }</style>",
                "<div class=\"t\"><div class=\"r\"><div class=\"c\"><b>Nome</b></div><div class=\"c\"><b>Valor</b></div></div>"
                        + "<div class=\"r\"><div class=\"c\">massa</div><div class=\"c\">2 kg</div></div></div><p>" + LONG + "</p>");
        assertEquals(List.of("Nome | Valor", "massa | 2 kg"), rows(page));
        assertEquals(1, page.tables().getFirst().headerRows());
    }

    @Test
    void cellsOverManyColumnsAndRowsKeepTheOthersInPlace() throws IOException {
        EpubBook.Page page = page("", "<table><caption>Notas</caption><thead><tr><th rowspan=\"2\">Aluno</th><th colspan=\"2\">Provas</th></tr>"
                + "<tr><th>P1</th><th>P2</th></tr></thead><tbody><tr><td colspan=\"3\">Turma A</td></tr>"
                + "<tr><td>Ana</td><td>7</td><td>9</td></tr></tbody></table>");
        assertEquals(List.of("Aluno | Provas×2", "P1 | P2", "Turma A×3", "Ana | 7 | 9"), rows(page));
        EpubTable table = page.tables().getFirst();
        assertEquals(2, table.headerRows());
        assertEquals(1, table.cells().get(2).column());
        assertEquals(true, table.isSection(2));
        assertEquals(1, table.caption().size());
    }

    @Test
    void wordsInCapitalsSetSmallerAreWrittenAsASentence() throws IOException {
        // Small capitals faked with a smaller size, as in many books converted by Calibre.
        assertEquals(List.of(new EpubBook.Block(0, "Todos os moralistas estão de acordo em que o remorso é ruim."),
                        new EpubBook.Block(0, "O CIP-BRASIL e a ABNT ficam como estão."),
                        new EpubBook.Block(0, "Estas palavras: Consagrado à memória dos educadores. Si monumentum requiris circumspice."),
                        new EpubBook.Block(0, "Fez o sinal do T e leu uma frase em versalete no meio.")),
                blocks("<p><small>TODOS OS MORALISTAS ESTÃO DE ACORDO </small>em que o remorso é ruim.</p>"
                        + "<p>O <small>CIP-BRASIL</small> e a <small>ABNT</small> ficam como estão.</p>"
                        + "<p>Estas palavras: c<small>ONSAGRADO À MEMÓRIA DOS EDUCADORES. </small>s<small>I MONUMENTUM REQUIRIS "
                        + "CIRCUMSPICE.</small></p><p>Fez o sinal do <small>T</small> e leu <small>UMA FRASE EM VERSALETE</small> no meio.</p>"));
    }

    @Test
    void theTableOfContentsAndTheImprintHaveOnlyTheirTitle() throws IOException {
        // Entries of the contents set as headings, and the centered lines of the imprint, are not titles.
        assertEquals(List.of("CHAPTER |Índice", "BODY |Ficha Técnica", "BODY |Egalitaire"),
                outline(EpubBook.blocks("<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\">"
                        + "<body><div epub:type=\"toc\"><h3>Índice</h3><h3><a href=\"a.xhtml\">Ficha Técnica</a></h3>"
                        + "<h3><a href=\"b.xhtml\">Egalitaire</a></h3></div></body></html>")));
        assertEquals(List.of("CHAPTER |Ficha Técnica", "BODY |Autor: David Eagleman", "BODY |" + LONG),
                outline(EpubBook.blocks("<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\">"
                        + "<head><style>.f { text-align: center }</style></head><body><div epub:type=\"imprint\">"
                        + "<h3>Ficha Técnica</h3><p class=\"f\">Autor: David Eagleman</p><p class=\"f\">" + LONG + "</p></div></body></html>")));
    }

    @Test
    void onlyTheNavOfTheContentsNamesTheChapters(@TempDir Path folder) throws Exception {
        // The page list and the landmarks point at the same files, and come first in the nav document.
        Path book = TestBooks.withNav(folder.resolve("livro.epub"),
                "<nav epub:type=\"page-list\"><ol><li><a href=\"c1.xhtml#p12\">12</a></li>"
                        + "<li><a href=\"c2.xhtml#p40\">40</a></li></ol></nav>"
                        + "<nav epub:type=\"landmarks\"><ol><li><a href=\"c2.xhtml\">Começo</a></li></ol></nav>"
                        + "<nav epub:type=\"toc\"><ol><li><a href=\"c1.xhtml\">Capítulo Um</a></li>"
                        + "<li><a href=\"c2.xhtml\">Capítulo Dois</a></li></ol></nav>",
                "<p>Primeiro texto.</p>", "<p>Segundo texto.</p>");
        assertEquals(List.of("Capítulo Um", "Capítulo Dois"), EpubBook.read(book).stream().map(EpubBook.Chapter::title).toList());
    }
}
