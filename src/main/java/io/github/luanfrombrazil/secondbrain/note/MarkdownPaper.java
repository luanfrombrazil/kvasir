package io.github.luanfrombrazil.secondbrain.note;

import javafx.concurrent.Worker;
import javafx.scene.layout.StackPane;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;

import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * The paper of a .md note: its HTML in a WebView, with the formulas drawn by KaTeX (4.5). It
 * changes at each pause in the typing, keeping its scroll. A double click on a block tells the
 * line of the .md it came from; a click on a link tells the note or the address.
 */
public final class MarkdownPaper extends StackPane {

    private final WebView view = new WebView();
    private final Path katex;
    private final Path noteFolder;
    private boolean loaded;
    private String pendingBody;
    private String pendingTitle;
    private Integer pendingLine;
    private IntConsumer onLine = line -> {
    };
    private Consumer<String> onNote = name -> {
    };
    private Consumer<String> onOpen = address -> {
    };

    /**
     * @param katex      the folder of the cache where KaTeX is copied, or null to go without
     * @param noteFolder the folder of the note, where its pictures are
     */
    public MarkdownPaper(Path katex, Path noteFolder) {
        this.katex = katex != null && MarkdownPage.installKatex(katex) ? katex : null;
        this.noteFolder = noteFolder;
        getStyleClass().add("markdown-paper");
        view.setContextMenuEnabled(false);
        WebEngine engine = view.getEngine();
        engine.setOnStatusChanged(e -> {
            String status = e.getData();
            if (status == null || status.isEmpty()) {
                return;
            }
            if (status.startsWith("line:")) {
                try {
                    onLine.accept(Integer.parseInt(status.substring(5).strip()));
                } catch (NumberFormatException ignored) {
                    // not a line
                }
            } else if (status.startsWith(MarkdownRenderer.NOTE_SCHEME)) {
                onNote.accept(java.net.URLDecoder.decode(status.substring(MarkdownRenderer.NOTE_SCHEME.length()),
                        java.nio.charset.StandardCharsets.UTF_8));
            } else if (status.startsWith("open:")) {
                onOpen.accept(status.substring(5));
            }
        });
        engine.getLoadWorker().stateProperty().addListener((o, a, state) -> {
            if (state == Worker.State.SUCCEEDED) {
                loaded = true;
                if (pendingBody != null) {
                    String body = pendingBody;
                    pendingBody = null;
                    show(pendingTitle, body);
                }
                if (pendingLine != null) {
                    showLine(pendingLine);
                    pendingLine = null;
                }
            }
        });
        getChildren().add(view);
    }

    /** Shows the note: the first time the whole page, after that only its body. */
    public void show(String title, String markdown) {
        String body = MarkdownRenderer.body(markdown);
        if (!loaded) {
            if (pendingTitle == null) {
                load(MarkdownPage.html(title, body, katex, noteFolder));
                pendingTitle = title;
            } else {
                pendingBody = markdown;
                pendingTitle = title;
            }
            return;
        }
        run("setTitle(" + MarkdownPage.jsString(title) + ")");
        run("update(" + MarkdownPage.jsString(body) + ")");
    }

    /**
     * A page given as text cannot read files, so with KaTeX it is written beside it and opened
     * from there; the pictures still come from the note's folder, by the page's base.
     */
    private void load(String html) {
        if (katex != null) {
            try {
                Path pages = java.nio.file.Files.createDirectories(katex.resolve("pages"));
                Path page = pages.resolve("note-" + Integer.toHexString(java.util.Objects.hashCode(noteFolder)) + ".html");
                java.nio.file.Files.writeString(page, html, java.nio.charset.StandardCharsets.UTF_8);
                view.getEngine().load(page.toUri().toString());
                return;
            } catch (java.io.IOException e) {
                // Without the file, the page goes as text, and the formulas as their TeX.
            }
        }
        view.getEngine().loadContent(html);
    }

    /** Scrolls to the block of this line of the .md (counted from 0) and marks it a moment. */
    public void showLine(int line) {
        if (!loaded) {
            pendingLine = line;
            return;
        }
        run("showLine(" + line + ")");
    }

    public void setOnLine(IntConsumer handler) {
        onLine = handler;
    }

    /** A click on [[name]]. */
    public void setOnNote(Consumer<String> handler) {
        onNote = handler;
    }

    /** A click on a link to a page or a file. */
    public void setOnOpen(Consumer<String> handler) {
        onOpen = handler;
    }

    WebView view() {
        return view;
    }

    private void run(String script) {
        try {
            view.getEngine().executeScript(script);
        } catch (RuntimeException e) {
            // A page still loading: the next pause shows it.
        }
    }
}
