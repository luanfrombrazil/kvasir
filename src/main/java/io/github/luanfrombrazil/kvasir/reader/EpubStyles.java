package io.github.luanfrombrazil.kvasir.reader;

import org.w3c.dom.Element;
import org.w3c.dom.Node;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the style sheets of an EPUB say about its blocks, only to recognize titles that are not
 * marked as such: how large, centered, uppercase or italic they are. The reader never sets the
 * text with these styles. Only rules for one tag or one class are read.
 */
final class EpubStyles {

    private static final Pattern RULE = Pattern.compile("([^{}]+)\\{([^{}]*)}");
    private static final Pattern SIZE = Pattern.compile("([0-9]*\\.?[0-9]+)\\s*(em|rem|%|px|pt)");

    private final Map<String, Map<String, String>> rules = new HashMap<>();

    void add(String css) {
        Matcher rule = RULE.matcher(css.replaceAll("(?s)/\\*.*?\\*/", ""));
        while (rule.find()) {
            Map<String, String> declarations = declarations(rule.group(2));
            for (String selector : rule.group(1).split(",")) {
                String name = selector.strip();
                if (name.matches("[\\w-]*(\\.[\\w-]+)?") && !name.isEmpty()) {
                    rules.computeIfAbsent(name, n -> new HashMap<>()).putAll(declarations);
                }
            }
        }
    }

    private static Map<String, String> declarations(String text) {
        Map<String, String> found = new HashMap<>();
        for (String declaration : text.split(";")) {
            int colon = declaration.indexOf(':');
            if (colon > 0) {
                found.put(declaration.substring(0, colon).strip().toLowerCase(Locale.ROOT),
                        declaration.substring(colon + 1).replace("!important", "").strip().toLowerCase(Locale.ROOT));
            }
        }
        return found;
    }

    private String own(Element element, String property) {
        String value = declarations(element.getAttribute("style")).get(property);
        if (value != null) {
            return value;
        }
        String tag = EpubBook.nameOf(element);
        for (String name : element.getAttribute("class").strip().split("\\s+")) {
            if (name.isEmpty()) {
                continue;
            }
            for (String selector : new String[]{tag + "." + name, "." + name}) {
                value = rules.getOrDefault(selector, Map.of()).get(property);
                if (value != null) {
                    return value;
                }
            }
        }
        return rules.getOrDefault(tag, Map.of()).get(property);
    }

    private String inherited(Element element, String property) {
        for (Node node = element; node instanceof Element e; node = node.getParentNode()) {
            String value = own(e, property);
            if (value != null && !value.equals("inherit")) {
                return value;
            }
        }
        return "";
    }

    /** The size of the text, 1 being the size the reader starts from. */
    double size(Element element) {
        double size = 1;
        for (Node node = element; node instanceof Element e; node = node.getParentNode()) {
            String value = own(e, "font-size");
            Matcher number = value == null ? null : SIZE.matcher(value);
            if (number == null || !number.matches()) {
                continue;
            }
            double amount = Double.parseDouble(number.group(1));
            switch (number.group(2)) {
                case "em" -> size *= amount;
                case "%" -> size *= amount / 100;
                case "rem" -> {
                    return size * amount;
                }
                case "px" -> {
                    return size * amount / 16;
                }
                default -> {
                    return size * amount / 12;
                }
            }
        }
        return size;
    }

    boolean centered(Element element) {
        for (Node node = element; node instanceof Element e; node = node.getParentNode()) {
            if (EpubBook.nameOf(e).equals("center") || e.getAttribute("align").equalsIgnoreCase("center")) {
                return true;
            }
        }
        return inherited(element, "text-align").equals("center");
    }

    boolean uppercase(Element element) {
        return inherited(element, "text-transform").equals("uppercase");
    }

    /** How the style sheet shows the element: "table", "table-row"; "" when it does not say. */
    String display(Element element) {
        String value = own(element, "display");
        return value == null ? "" : value;
    }

    boolean bold(Element element) {
        for (Node node = element; node instanceof Element e; node = node.getParentNode()) {
            String weight = own(e, "font-weight");
            if (weight != null && !weight.equals("inherit")) {
                return weight.startsWith("bold") || weight.matches("[6-9]00");
            }
            if (EpubBook.nameOf(e).matches("b|strong|th")) {
                return true;
            }
        }
        return false;
    }

    boolean italic(Element element) {
        for (Node node = element; node instanceof Element e; node = node.getParentNode()) {
            String style = own(e, "font-style");
            if (style != null && !style.equals("inherit")) {
                return style.startsWith("italic") || style.startsWith("oblique");
            }
            if (EpubBook.nameOf(e).matches("i|em|cite")) {
                return true;
            }
        }
        return false;
    }

    /** Whether most of the text inside is italic, by the block itself or by the elements in it. */
    boolean mostlyItalic(Element element) {
        int[] count = new int[2];
        count(element, count);
        return count[1] > count[0] * 0.6;
    }

    private void count(Element element, int[] count) {
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element inner) {
                count(inner, count);
            } else if (child.getNodeType() == Node.TEXT_NODE) {
                int length = child.getTextContent().strip().length();
                count[0] += length;
                if (length > 0 && italic(element)) {
                    count[1] += length;
                }
            }
        }
    }
}
