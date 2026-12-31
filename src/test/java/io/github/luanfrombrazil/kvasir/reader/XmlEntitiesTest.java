package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.library.LibraryItem;
import io.github.luanfrombrazil.kvasir.library.LibraryScanner;
import io.github.luanfrombrazil.kvasir.xml.Xml;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Node;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A book cannot bring a file of the computer into its text (N-2): the entities and the DTD of
 * an EPUB that point outside it are not read, in the reader nor in the scan of the Biblioteca.
 */
class XmlEntitiesTest {

    @TempDir
    Path temp;

    @Test
    void aChapterDoesNotBringAFileOfTheComputer() throws Exception {
        String general = "<!DOCTYPE html [<!ENTITY x SYSTEM \"" + secret().toUri() + "\">]>";
        String read = text(general, "&x;");
        assertTrue(read.contains("antes"), read);
        assertFalse(read.contains("SENHA"), "an entity brought the file into the text");
        // A DTD of the computer, or of a site to send it to: never fetched, so one not there breaks nothing.
        String parameter = "<!DOCTYPE html [<!ENTITY % p SYSTEM \"" + temp.resolve("nao-existe.dtd").toUri() + "\"> %p;]>";
        assertTrue(text(parameter, "").contains("antes"), "the parser went to fetch a DTD outside the book");
    }

    @Test
    void theNamesOfHtmlAreReadOnlyWhereTheyAreNames() throws Exception {
        assertEquals("© 2020 <![CDATA[ &copy; ]]>", body("<p>&copy; 2020 <![CDATA[ &copy; ]]><!-- &eacute; --></p>")
                .replace("\n", ""), "text as written in CDATA was changed");
        assertFalse(body("<!DOCTYPE html [<!ENTITY copy \"Editora X\">]><p>&copy;</p>").contains("©"),
                "the name the document declares itself took the meaning of HTML");
        byte[] utf16 = "<html><body><p>caf&eacute;</p></body></html>".getBytes(StandardCharsets.UTF_16);
        assertEquals("café", Xml.parse(new ByteArrayInputStream(utf16)).getDocumentElement().getTextContent());
    }

    /** The body as the parser reads it, its CDATA marked as such. */
    private static String body(String page) throws IOException {
        String xml = page.startsWith("<!DOCTYPE") ? page.replace("]><p>", "]><html><body><p>") + "</body></html>"
                : "<html><body>" + page + "</body></html>";
        StringBuilder text = new StringBuilder();
        Node p = Xml.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))).getElementsByTagName("p").item(0);
        for (Node child = p.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child.getNodeType() == Node.CDATA_SECTION_NODE) {
                text.append("<![CDATA[").append(child.getNodeValue()).append("]]>");
            } else if (child.getNodeType() == Node.TEXT_NODE) {
                text.append(child.getNodeValue());
            } else if (child.getNodeType() == Node.ENTITY_REFERENCE_NODE) {
                text.append(child.getTextContent());
            }
        }
        return text.toString();
    }

    @Test
    void theScanOfTheBibliotecaDoesNotBringIt() throws Exception {
        Path book = temp.resolve("livro.epub");
        try (OutputStream out = Files.newOutputStream(book); ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "mimetype", "application/epub+zip");
            put(zip, "META-INF/container.xml", """
                    <?xml version="1.0"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles><rootfile full-path="content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                    </container>""");
            put(zip, "content.opf", "<?xml version=\"1.0\"?><!DOCTYPE package [<!ENTITY x SYSTEM \""
                    + secret().toUri() + "\"><!ENTITY % p SYSTEM \"" + temp.resolve("nao-existe.dtd").toUri()
                    + "\"> %p;]><package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\">"
                    + "<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:title>Livro &x;</dc:title></metadata>"
                    + "<manifest/><spine/></package>");
        }
        LibraryItem item = LibraryScanner.read(book, LibraryItem.Kind.BOOK);
        assertEquals("Livro", String.valueOf(item.title()).strip(), "the title is not the book's");
    }

    /** The text of a chapter, or nothing when it cannot be read. */
    private static String text(String doctype, String body) {
        try {
            return EpubBook.blocks("<?xml version=\"1.0\"?>" + doctype
                    + "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body><p>antes " + body + " depois</p></body></html>")
                    .toString();
        } catch (IOException unreadable) {
            return "";
        }
    }

    private Path secret() throws IOException {
        return Files.writeString(temp.resolve("segredo.txt"), "SENHA-123");
    }

    private static void put(ZipOutputStream zip, String name, String text) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
