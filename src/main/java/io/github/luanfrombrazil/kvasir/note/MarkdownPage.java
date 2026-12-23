package io.github.luanfrombrazil.kvasir.note;

import io.github.luanfrombrazil.kvasir.ui.Palette;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The page around the HTML of a .md note: the paper, its style and the script that draws the
 * formulas with KaTeX, offline. KaTeX comes inside the app and is copied once to the cache, so
 * the WebView reads it as plain files.
 */
public final class MarkdownPage {

    static final String KATEX_VERSION = "0.16.47";
    private static final String KATEX = "META-INF/resources/webjars/katex/" + KATEX_VERSION + "/dist/";
    private static final Pattern FONT = Pattern.compile("url\\((fonts/[^)]+)\\)");

    private MarkdownPage() {
    }

    /**
     * Copies KaTeX to this folder, once, and says whether it is there. Without it the formulas
     * stay as their TeX, in a monospaced font.
     */
    public static boolean installKatex(Path folder) {
        Path home = folder.resolve(KATEX_VERSION);
        if (Files.exists(home.resolve("katex.min.js")) && Files.exists(home.resolve("katex.min.css"))) {
            return true;
        }
        try (InputStream css = MarkdownPage.class.getClassLoader().getResourceAsStream(KATEX + "katex.min.css")) {
            if (css == null) {
                return false;
            }
            Files.createDirectories(home.resolve("fonts"));
            String style = new String(css.readAllBytes(), StandardCharsets.UTF_8);
            Set<String> fonts = new LinkedHashSet<>();
            Matcher matcher = FONT.matcher(style);
            while (matcher.find()) {
                fonts.add(matcher.group(1));
            }
            for (String font : fonts) {
                copy(font, home.resolve(font));
            }
            copy("katex.min.js", home.resolve("katex.min.js"));
            // The style last: its presence says the copy is complete.
            Files.writeString(home.resolve("katex.min.css"), style, StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static void copy(String resource, Path target) throws IOException {
        try (InputStream in = MarkdownPage.class.getClassLoader().getResourceAsStream(KATEX + resource)) {
            if (in != null) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    /**
     * The whole page, which the paper loads once; then only the body changes, by update(html),
     * so the paper keeps its scroll while the note is written.
     *
     * @param katex     the folder given to {@link #installKatex}, or null to go without
     * @param noteFolder where the note is, so its pictures are found
     */
    public static String html(String title, String body, Path katex, Path noteFolder) {
        Path home = katex == null ? null : katex.resolve(KATEX_VERSION);
        boolean withKatex = home != null && Files.exists(home.resolve("katex.min.js"));
        StringBuilder page = new StringBuilder("<!DOCTYPE html><html><head><meta charset=\"utf-8\">");
        if (noteFolder != null) {
            page.append("<base href=\"").append(MarkdownRenderer.escape(noteFolder.toUri().toString())).append("\">");
        }
        if (withKatex) {
            page.append("<link rel=\"stylesheet\" href=\"").append(home.resolve("katex.min.css").toUri()).append("\">");
            page.append("<script src=\"").append(home.resolve("katex.min.js").toUri()).append("\"></script>");
        }
        page.append("<style>").append(STYLE).append("</style><script>").append(SCRIPT).append("</script></head><body>");
        page.append("<article class=\"paper\"><h1 class=\"note-title\">").append(MarkdownRenderer.escape(title))
                .append("</h1><div id=\"content\">").append(body).append("</div></article></body></html>");
        return page.toString();
    }

    /** A JavaScript string with this text, for update(…) and the like. */
    public static String jsString(String text) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case ' ' -> out.append("\\u2028");
                case ' ' -> out.append("\\u2029");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }

    /** The paper as in the PDF of a .tex: white, with the margins and the type of an article. */
    private static final String STYLE = "html { background: " + Palette.hex(Palette.PAPER_DESK) + "; }\n" + """
            body { margin: 0; padding: 24px 0 48px; }
            .paper { box-sizing: border-box; background: #fff; color: #1d1d1f; max-width: 794px; min-height: 1000px;
              margin: 0 auto; padding: 72px 84px; box-shadow: 0 1px 4px rgba(0,0,0,.18);
              font-family: "Latin Modern Roman", "CMU Serif", "Georgia", "Times New Roman", serif;
              font-size: 17px; line-height: 1.55; }
            .note-title { text-align: center; font-weight: normal; font-size: 2em; margin: 0 0 1.2em; }
            h1, h2, h3, h4, h5, h6 { font-weight: bold; line-height: 1.25; margin: 1.4em 0 .5em; }
            h1 { font-size: 1.6em; } h2 { font-size: 1.35em; } h3 { font-size: 1.15em; } h4, h5, h6 { font-size: 1em; }
            p { margin: 0 0 .8em; text-align: justify; hyphens: auto; }
            a { color: #2a5db0; text-decoration: none; }
            a[href^="note:"] { border-bottom: 1px dashed #2a5db0; }
            a:hover { text-decoration: underline; }
            code, pre { font-family: "JetBrains Mono", "Fira Code", "DejaVu Sans Mono", monospace; font-size: .85em; }
            code { background: #f2f2f4; padding: .1em .3em; border-radius: 3px; }
            pre { background: #f6f6f8; padding: .8em 1em; border-radius: 4px; overflow-x: auto; line-height: 1.4; }
            pre code { background: none; padding: 0; }
            blockquote { margin: 0 0 .8em; padding: 0 1em; color: #555; border-left: 3px solid #d0d0d6; }
            ul, ol { margin: 0 0 .8em; padding-left: 1.6em; }
            li > p { margin-bottom: .3em; }
            li:has(> input[type=checkbox]) { list-style: none; margin-left: -1.3em; }
            input[type=checkbox] { margin-right: .5em; }
            table { border-collapse: collapse; margin: 0 auto 1em; }
            th, td { border-top: 1px solid #999; border-bottom: 1px solid #999; padding: .3em .8em; }
            th { border-top: 2px solid #333; border-bottom: 1px solid #333; }
            hr { border: 0; border-top: 1px solid #ccc; margin: 1.5em 0; }
            img { max-width: 100%; display: block; margin: .5em auto; }
            .math.display { display: block; text-align: center; margin: .8em 0; overflow-x: auto; }
            .math.raw { font-family: monospace; color: #555; }
            .marked { background: #fff3b0; transition: background 1.2s; }
            """;

    /**
     * Draws the formulas, marks a block, scrolls to a line, and tells the app about a double
     * click (line:N) or a link (note:name, open:url) through the window's status.
     */
    private static final String SCRIPT = """
            function drawMath(root) {
              root.querySelectorAll('.math').forEach(function (el) {
                if (window.katex) {
                  try { katex.render(el.textContent, el, { displayMode: el.classList.contains('display'), throwOnError: false }); }
                  catch (e) { el.classList.add('raw'); }
                } else { el.classList.add('raw'); }
              });
            }
            function update(html) {
              var content = document.getElementById('content');
              content.innerHTML = html;
              drawMath(content);
            }
            function setTitle(title) { document.querySelector('.note-title').textContent = title; }
            function blockAt(line) {
              var best = null, bestLine = -1;
              document.querySelectorAll('[data-line]').forEach(function (el) {
                var n = parseInt(el.getAttribute('data-line'));
                if (n <= line && n >= bestLine) { best = el; bestLine = n; }
              });
              return best;
            }
            function showLine(line) {
              var el = blockAt(line);
              if (!el) { return; }
              el.scrollIntoView({ block: 'center' });
              el.classList.add('marked');
              setTimeout(function () { el.classList.remove('marked'); }, 900);
            }
            document.addEventListener('DOMContentLoaded', function () { drawMath(document); });
            document.addEventListener('dblclick', function (e) {
              var el = e.target.closest('[data-line]');
              if (el) { window.status = 'line:' + el.getAttribute('data-line'); window.status = ''; }
            });
            document.addEventListener('click', function (e) {
              var a = e.target.closest('a[href]');
              if (!a) { return; }
              e.preventDefault();
              var href = a.getAttribute('href');
              window.status = (href.indexOf('note:') === 0 ? '' : 'open:') + (href.indexOf('note:') === 0 ? href : a.href);
              window.status = '';
            });
            """;
}
