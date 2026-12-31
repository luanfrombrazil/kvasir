package io.github.luanfrombrazil.kvasir.xml;

import org.w3c.dom.Document;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the XML of a file that comes from anywhere, as an EPUB: nothing it names outside itself
 * is read, neither an entity nor a DTD, so a book cannot bring a file of the computer into its
 * text, nor send one to a site. The named characters of HTML (&amp;nbsp;, &amp;eacute;...), which the
 * DTD of XHTML would declare, are read as the characters they name.
 */
public final class Xml {

    /** The most of a document read: past it the file is not read, rather than filling the memory. */
    private static final int MOST = 64 * 1024 * 1024;
    private static final Pattern NAMED = Pattern.compile("&([A-Za-z][A-Za-z0-9]*);");
    private static final Pattern DECLARED = Pattern.compile("<!ENTITY\\s+([A-Za-z][A-Za-z0-9]*)");
    /** Where an &name; is text as it is written, not a name. */
    private static final Pattern LITERAL = Pattern.compile("<!\\[CDATA\\[.*?]]>|<!--.*?-->|<\\?.*?\\?>", Pattern.DOTALL);
    private static final Map<String, String> HTML = html();

    private Xml() {
    }

    public static Document parse(InputStream in) throws IOException {
        byte[] bytes = read(in);
        Charset charset = charset(bytes);
        byte[] numbered = numbered(new String(bytes, charset)).getBytes(charset);
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(numbered));
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException(e);
        }
    }

    /**
     * The bytes of a document, as many as a document may have: a larger one, such as a page of a book
     * unzipped from a few bytes into gigabytes, is an error rather than filling the memory.
     */
    public static byte[] read(InputStream in) throws IOException {
        byte[] bytes = in.readNBytes(MOST + 1);
        if (bytes.length > MOST) {
            throw new IOException("XML larger than " + MOST + " bytes");
        }
        return bytes;
    }

    /**
     * How the characters are written, so that only the names change: UTF-16 by its mark or its first "&lt;";
     * any other byte by byte, since every other encoding of a document writes the names in ASCII.
     */
    private static Charset charset(byte[] bytes) {
        if (bytes.length >= 2 && (bytes[0] == (byte) 0xFE && bytes[1] == (byte) 0xFF || bytes[0] == 0 && bytes[1] == '<')) {
            return StandardCharsets.UTF_16BE;
        }
        if (bytes.length >= 2 && (bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xFE || bytes[0] == '<' && bytes[1] == 0)) {
            return StandardCharsets.UTF_16LE;
        }
        return StandardCharsets.ISO_8859_1;
    }

    /** Each &amp;name; of HTML as its number, but in CDATA, comments and instructions, or one the document declares. */
    private static String numbered(String text) {
        Set<String> own = new HashSet<>();
        Matcher declared = DECLARED.matcher(text);
        while (declared.find()) {
            own.add(declared.group(1));
        }
        StringBuilder out = new StringBuilder(text.length());
        Matcher literal = LITERAL.matcher(text);
        int at = 0;
        while (literal.find()) {
            out.append(numbered(text.substring(at, literal.start()), own)).append(literal.group());
            at = literal.end();
        }
        return out.append(numbered(text.substring(at), own)).toString();
    }

    private static String numbered(String text, Set<String> own) {
        return NAMED.matcher(text).replaceAll(name -> {
            String code = own.contains(name.group(1)) ? null : HTML.get(name.group(1));
            return Matcher.quoteReplacement(code == null ? name.group() : "&#" + code + ";");
        });
    }

    private static Map<String, String> html() {
        Properties names = new Properties();
        try (InputStream in = Xml.class.getResourceAsStream("html-entities.properties")) {
            names.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException("The named characters of HTML are not in the app", e);
        }
        Map<String, String> codes = new HashMap<>();
        names.forEach((name, code) -> codes.put(name.toString(), code.toString()));
        return Map.copyOf(codes);
    }
}
