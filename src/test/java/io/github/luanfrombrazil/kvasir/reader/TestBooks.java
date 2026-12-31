package io.github.luanfrombrazil.kvasir.reader;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Small books made for the tests, so that no test needs a book from outside the repository. */
public final class TestBooks {

    private TestBooks() {
    }

    /**
     * An EPUB with one chapter for each title: a heading, a table, thirty paragraphs and a section
     * "Exercícios" at the end.
     */
    public static Path epub(Path file, String... titles) throws Exception {
        String[] bodies = new String[titles.length];
        for (int c = 0; c < titles.length; c++) {
            StringBuilder body = new StringBuilder("<h1>" + titles[c] + "</h1><table><tr><th>Função</th><th>Derivada</th></tr>"
                    + "<tr><td>seno de x</td><td>cosseno de x</td></tr></table>");
            for (int i = 1; i <= 30; i++) {
                body.append("<p>Parágrafo ").append(i).append(". Suponha que você precise derivar a função composta; ")
                        .append("a regra da cadeia resolve: deriva-se a função de fora, avaliada na de dentro, ")
                        .append("e multiplica-se pela derivada da função de dentro.</p>");
            }
            body.append("<h2>Exercícios</h2><p>Derive as funções da lista, uma por uma, e confira o resultado.</p>");
            bodies[c] = body.toString();
        }
        return chapters(file, bodies);
    }

    /** An EPUB with one chapter for each body given, as written. */
    public static Path chapters(Path file, String... bodies) throws Exception {
        return withNav(file, null, bodies);
    }

    /** The same, with this body of an EPUB 3 nav document (nav.xhtml), or null for none. */
    public static Path withNav(Path file, String nav, String... bodies) throws Exception {
        StringBuilder items = new StringBuilder(nav == null ? ""
                : "<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>");
        StringBuilder spine = new StringBuilder();
        for (int i = 1; i <= bodies.length; i++) {
            items.append("<item id=\"c").append(i).append("\" href=\"c").append(i).append(".xhtml\" media-type=\"application/xhtml+xml\"/>");
            spine.append("<itemref idref=\"c").append(i).append("\"/>");
        }
        try (OutputStream out = Files.newOutputStream(file); ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "mimetype", "application/epub+zip");
            put(zip, "META-INF/container.xml", """
                    <?xml version="1.0"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                    </container>""");
            put(zip, "OEBPS/content.opf", """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Livro</dc:title></metadata>
                      <manifest>%s</manifest>
                      <spine>%s</spine>
                    </package>""".formatted(items, spine));
            if (nav != null) {
                put(zip, "OEBPS/nav.xhtml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                        + "<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\">"
                        + "<head><title>Sumário</title></head><body>" + nav + "</body></html>");
            }
            for (int c = 0; c < bodies.length; c++) {
                put(zip, "OEBPS/c" + (c + 1) + ".xhtml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                        + "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>1</title></head><body>"
                        + bodies[c] + "</body></html>");
            }
        }
        return file;
    }

    /** A PDF of that many pages, a line of text on the first. */
    public static Path pdf(Path file, int pages) throws Exception {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 14);
                content.newLineAtOffset(72, 690);
                content.showText("A regra da cadeia deriva a funcao composta por partes.");
                content.endText();
            }
            for (int i = 1; i < pages; i++) {
                document.addPage(new PDPage());
            }
            document.save(file.toFile());
        }
        return file;
    }

    private static void put(ZipOutputStream zip, String name, String text) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
