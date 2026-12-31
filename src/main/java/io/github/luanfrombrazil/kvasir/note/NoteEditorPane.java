package io.github.luanfrombrazil.kvasir.note;

import io.github.luanfrombrazil.kvasir.log.Log;
import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import io.github.luanfrombrazil.kvasir.ui.AppDialog;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Menus;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.LineNumberFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * A note: the .tex on the left and its PDF on the right. Saves about a second after the user
 * stops typing; compiles only on Ctrl S or the button. A failed compilation never removes the last good PDF.
 */
public final class NoteEditorPane extends BorderPane {

    private static final double TYPING_PAUSE_SECONDS = 1;
    private static final String LINK_START = "\\nota{";

    /**
     * Enter leaves the braces of a command or the math, continues or ends a list, and keeps the indent
     * (see TexEnter); Shift Enter only breaks the line. Each is one step of undo.
     */
    private void enter(KeyEvent e) {
        if (e.isConsumed()) {
            return;
        }
        if (e.getCode() != KeyCode.ENTER || e.isShortcutDown() || e.isAltDown()) {
            return;
        }
        e.consume();
        int caret = code.getCaretPosition();
        if (e.isShiftDown()) {
            apply(new TexEdits.Edit(code.getSelection().getStart(), code.getSelection().getEnd(), "\n",
                    code.getSelection().getStart() + 1, code.getSelection().getStart() + 1));
            return;
        }
        if (code.getSelection().getLength() > 0) {
            code.replaceSelection("");
            caret = code.getCaretPosition();
        }
        apply(markdown ? MarkdownEdits.enter(code.getText(), caret) : TexEnter.enter(code.getText(), caret));
    }

    /**
     * Home and End go to the start and the end of the piece of the line that is seen; pressed again, to
     * those of the real line.
     */
    private void homeAndEnd(KeyEvent e) {
        if (e.isConsumed()) {
            return;
        }
        boolean home = e.getCode() == KeyCode.HOME;
        if (!home && e.getCode() != KeyCode.END || e.isShortcutDown() || e.isAltDown()) {
            return;
        }
        e.consume();
        var policy = e.isShiftDown() ? org.fxmisc.richtext.NavigationActions.SelectionPolicy.ADJUST
                : org.fxmisc.richtext.NavigationActions.SelectionPolicy.CLEAR;
        int before = code.getCaretPosition();
        if (home) {
            code.lineStart(policy);
        } else {
            code.lineEnd(policy);
        }
        if (code.getCaretPosition() == before) {
            if (home) {
                code.paragraphStart(policy);
            } else {
                code.paragraphEnd(policy);
            }
        }
        code.requestFollowCaret();
    }

    /** Tab and Shift Tab move the lines in or out; Ctrl Shift F nests the whole note again. */
    private void indentKeys(KeyEvent e) {
        if (e.isConsumed()) {
            return;
        }
        if (Shortcuts.matches(Shortcuts.REFORMAT, e)) {
            e.consume();
            if (!markdown) {
                reformat();
            }
            return;
        }
        if (e.getCode() != KeyCode.TAB || e.isShortcutDown() || e.isAltDown()) {
            return;
        }
        e.consume();
        apply(TexIndent.shift(code.getText(), code.getSelection().getStart(), code.getSelection().getEnd(),
                e.isShiftDown()));
    }

    /** Ctrl Shift F: every line at the depth of its environments; the cursor stays on its line. */
    void reformat() {
        String text = code.getText();
        String done = TexIndent.reformat(text);
        if (done.equals(text)) {
            return;
        }
        int paragraph = code.getCurrentParagraph();
        int fromEnd = code.getParagraph(paragraph).length() - code.getCaretColumn();
        code.getUndoManager().preventMerge();
        code.replaceText(done);
        code.getUndoManager().preventMerge();
        int line = Math.min(paragraph, code.getParagraphs().size() - 1);
        int length = code.getParagraph(line).length();
        code.moveTo(line, Math.max(0, Math.min(length, length - fromEnd)));
        code.requestFollowCaret();
    }

    private void alignEnd() {
        if (markdown) {
            return;
        }
        if (code.getSelection().getLength() > 0) {
            return;
        }
        int caret = code.getCaretPosition();
        String line = code.getText(code.getCurrentParagraph());
        if (!line.stripLeading().startsWith("\\end")) {
            return;
        }
        TexEdits.Edit edit = TexIndent.alignEnd(code.getText(), caret);
        if (edit != null) {
            code.replaceText(edit.start(), edit.end(), edit.text());
            code.moveTo(edit.selectStart());
        }
    }

    /** In a cell of a table: Tab and Shift Tab go to the next and the previous cell, Enter to the one below. */
    private void tableKeys(KeyEvent e) {
        if (markdown || e.isConsumed() || e.isShortcutDown() || e.isAltDown() || code.getSelection().getLength() > 0
                && !TexTable.PLACEHOLDER.equals(code.getSelectedText())) {
            return;
        }
        TexTable.Move move;
        if (e.getCode() == KeyCode.TAB) {
            move = e.isShiftDown() ? TexTable.Move.PREVIOUS : TexTable.Move.NEXT;
        } else if (e.getCode() == KeyCode.ENTER && !e.isShiftDown()) {
            move = TexTable.Move.DOWN;
        } else {
            return;
        }
        TexEdits.Edit edit = TexTable.move(code.getText(), code.getSelection().getStart(), move);
        if (edit != null) {
            e.consume();
            apply(edit);
        }
    }

    /** Tabela: a grid to pick the rows and the columns; a click writes the table at the cursor. */
    private void showTablePicker(javafx.scene.Node under) {
        int columns = 10;
        int rows = 8;
        javafx.scene.layout.GridPane grid = new javafx.scene.layout.GridPane();
        grid.setHgap(3);
        grid.setVgap(3);
        Label size = new Label(" ");
        size.getStyleClass().add("table-size");
        javafx.stage.Popup popup = new javafx.stage.Popup();
        javafx.scene.layout.Region[][] squares = new javafx.scene.layout.Region[rows][columns];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                javafx.scene.layout.Region square = new javafx.scene.layout.Region();
                square.getStyleClass().add("table-square");
                square.setPrefSize(16, 16);
                int row = r + 1;
                int column = c + 1;
                square.setOnMouseEntered(e -> {
                    size.setText(row + " x " + column);
                    for (int i = 0; i < rows; i++) {
                        for (int j = 0; j < columns; j++) {
                            squares[i][j].pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("on"),
                                    i < row && j < column);
                        }
                    }
                });
                square.setOnMouseClicked(e -> {
                    popup.hide();
                    insertTable(row, column);
                });
                squares[r][c] = square;
                grid.add(square, c, r);
            }
        }
        VBox box = new VBox(8, grid, size);
        box.getStyleClass().add("table-picker");
        box.getStylesheets().setAll(getScene().getStylesheets());
        popup.getContent().setAll(box);
        popup.setAutoHide(true);
        javafx.geometry.Bounds at = under.localToScreen(under.getBoundsInLocal());
        popup.show(under, at.getMinX(), at.getMaxY() + 4);
    }

    /** Writes a table of rows × columns at the cursor, the first cell selected. */
    void insertTable(int rows, int columns) {
        if (markdown) {
            apply(MarkdownEdits.table(code.getText(), code.getCaretPosition(), rows, columns));
            return;
        }
        apply(TexTable.create(code.getText(), code.getCaretPosition(), rows, columns));
    }

    TexCompleter completer() {
        return completer;
    }

    CodeArea area() {
        return code;
    }

    /**
     * The right click on the text (menus de contexto, 4.1): undo, the clipboard, wrapping the
     * selection, find and compile, each with its keys.
     */
    private javafx.scene.control.ContextMenu textMenu() {
        javafx.scene.control.MenuItem undo = Menus.item("Desfazer", Shortcuts.UNDO, code::undo);
        javafx.scene.control.MenuItem redo = Menus.item("Refazer", Shortcuts.REDO, code::redo);
        javafx.scene.control.MenuItem cut = Menus.item("Recortar", Shortcuts.CUT, code::cut);
        javafx.scene.control.MenuItem copy = Menus.item("Copiar", code::copy);
        if (io.github.luanfrombrazil.kvasir.ui.Menus.shortcutsShown()) {
            copy.setAccelerator(Shortcuts.ctrl(javafx.scene.input.KeyCode.C));
        }
        javafx.scene.control.MenuItem paste = Menus.item("Colar", Shortcuts.PASTE, code::paste);
        javafx.scene.control.Menu wrap = Menus.sub("Envolver seleção", List.of(
                Menus.item("Negrito", Shortcuts.BOLD, this::bold),
                Menus.item("Itálico", Shortcuts.ITALIC, this::italic),
                Menus.item("Fórmula $…$", () -> wrapSelection("$", "$")),
                Menus.item("Fórmula em destaque", () -> {
                    if (markdown) {
                        wrapSelection("$$\n  ", "\n$$");
                    } else {
                        wrapSelection("\\[\n  ", "\n\\]");
                    }
                })));
        List<javafx.scene.control.MenuItem> sections = new java.util.ArrayList<>();
        List<String> mdLabels = MarkdownEdits.headingLabels();
        for (int level = 1; markdown && level < mdLabels.size(); level++) {
            int chosen = level;
            sections.add(Menus.item(mdLabels.get(level), () -> {
                var selection = code.getSelection();
                apply(MarkdownEdits.heading(code.getText(), selection.getStart(), selection.getEnd(), chosen));
            }));
        }
        for (TexEdits.Heading heading : TexEdits.Heading.values()) {
            if (!markdown && heading != TexEdits.Heading.TEXT) {
                sections.add(Menus.item(heading.label(), () -> {
                    var selection = code.getSelection();
                    apply(TexEdits.heading(code.getText(), selection.getStart(), selection.getEnd(), heading));
                }));
            }
        }
        List<javafx.scene.control.MenuItem> inserts = new java.util.ArrayList<>(List.of(
                Menus.item("Citação…", () -> showCitations(m -> code.getCaretBounds()
                        .ifPresent(b -> m.show(code, b.getMinX(), b.getMaxY())))),
                Menus.item("Referência a nota…", () -> {
                    code.insertText(code.getCaretPosition(), linkStart());
                    code.requestFocus();
                }),
                Menus.item("Figura…", this::insertFigure),
                Menus.sub(markdown ? "Título" : "Seção", sections)));
        if (markdown) {
            inserts.removeFirst();
        }
        javafx.scene.control.Menu insert = Menus.sub("Inserir", inserts);
        javafx.scene.control.MenuItem onPaper = Menus.item(markdown ? "Mostrar no papel" : "Mostrar no PDF",
                () -> showOnPaper(code.getCurrentParagraph()));
        List<javafx.scene.control.MenuItem> items = new java.util.ArrayList<>(List.of(undo, redo, Menus.line(), cut, copy,
                paste, Menus.line(), wrap, insert, onPaper, Menus.line(),
                Menus.item("Buscar", Shortcuts.FIND, this::showFind),
                Menus.item("Selecionar tudo", Shortcuts.SELECT_ALL, code::selectAll)));
        items.add(Menus.line());
        items.add(Menus.item("Compilar", Shortcuts.COMPILE, this::saveAndCompile));
        javafx.scene.control.ContextMenu menu = Menus.menu(items);
        menu.setOnShowing(e -> {
            boolean none = code.getSelection().getLength() == 0;
            undo.setDisable(!code.isUndoAvailable());
            redo.setDisable(!code.isRedoAvailable());
            cut.setDisable(none);
            copy.setDisable(none);
            wrap.setDisable(none);
            onPaper.setDisable(!markdown && syncTex().isEmpty());
            paste.setDisable(!javafx.scene.input.Clipboard.getSystemClipboard().hasString());
        });
        return menu;
    }
    private static final String ERROR_LINE_STYLE = "tex-error-line";

    private final Supplier<Path> texFile;
    /** A .md note: its paper is HTML in a WebView, made again by Compilar or Ctrl S, as a .tex (4.5, D-80). */
    private final boolean markdown;
    private MarkdownPaper markdownPaper;
    private java.util.function.Consumer<String> onNoteLink = name -> {
    };
    private java.util.function.Consumer<String> onOpenLink = address -> {
    };
    private final Path cacheFolder;
    private final Supplier<String> preamble;
    private final Supplier<String> title;
    private final Supplier<List<NoteLinks.Target>> linkTargets;
    private final ContextMenu suggestions = new ContextMenu();
    private final CodeArea code;
    private TexCompleter completer;
    private final PdfView pdf = new PdfView();
    private final Label status = new Label();
    private final SplitPane split = new SplitPane();
    private final VirtualizedScrollPane<CodeArea> codeScroll;
    /** The bar that shows where dragged pictures will go, and the layer above the text that holds it. */
    private final javafx.scene.layout.Region dropBar = new javafx.scene.layout.Region();
    private final Pane dropLayer = new Pane(dropBar);
    private final PauseTransition typingPause = new PauseTransition(Duration.seconds(TYPING_PAUSE_SECONDS));
    private final AtomicLong latestCompile = new AtomicLong();
    private boolean compiling;
    private boolean compileAgain;
    private VBox editorColumn;
    private StackPane paper;

    /** @param cacheFolder where the compiled PDF goes; it only leaves the cache on export (D-53) */
    public NoteEditorPane(Supplier<Path> texFile, Path cacheFolder, Supplier<String> preamble, Supplier<String> title,
                          Supplier<List<NoteLinks.Target>> linkTargets, Runnable onClose) throws IOException {
        this.texFile = texFile;
        this.closer = onClose;
        this.linkTargets = linkTargets;
        this.preamble = preamble;
        this.title = title;
        this.cacheFolder = cacheFolder;
        this.markdown = NoteFormat.of(texFile.get()) == NoteFormat.MD;

        known = Files.readString(texFile.get(), StandardCharsets.UTF_8);
        code = new CodeArea(markdown ? known : NoteDocument.source(known)) {
            /**
             * Every edit passes here (typing, paste, completion, Vim): one that writes in a cell of a
             * table holding only the placeholder takes its place, wherever the caret came from.
             */
            @Override
            public void replace(int start, int end,
                                org.fxmisc.richtext.model.StyledDocument<java.util.Collection<String>, String, java.util.Collection<String>> replacement) {
                String written = replacement.getText();
                int dot = written.isBlank() || markdown ? -1 : TexTable.placeholderAt(getText(), start, end);
                if (dot < 0) {
                    super.replace(start, end, replacement);
                    return;
                }
                int from = start == end ? dot : Math.min(start, dot);
                int to = start == end ? dot + TexTable.PLACEHOLDER.length() : Math.max(end, dot + TexTable.PLACEHOLDER.length());
                super.replace(from, to, replacement);
                moveTo(from + written.length());
            }

            /** Pasted lines keep their nesting, moved to the indent of the place. */
            @Override
            public void paste() {
                javafx.scene.input.Clipboard clipboard = javafx.scene.input.Clipboard.getSystemClipboard();
                if (!clipboard.hasString()) {
                    super.paste();
                    return;
                }
                int start = getSelection().getStart();
                String line = getText(getCurrentParagraph()).substring(0, Math.min(getCaretColumn(),
                        getText(getCurrentParagraph()).length()));
                String indent = TexEnter.indentOf(line);
                String written = TexIndent.pasted(clipboard.getString(), indent);
                apply(new TexEdits.Edit(start, getSelection().getEnd(), written, start + written.length(),
                        start + written.length()));
            }
        };
        codeScroll = new VirtualizedScrollPane<>(code);
        code.setParagraphGraphicFactory(LineNumberFactory.get(code));
        code.getStyleClass().add("tex-code");
        if (markdown) {
            code.getStyleClass().add("md-code");
        }
        code.setContextMenu(textMenu());
        completer = new TexCompleter(code, preamble, () -> citations.get().stream()
                .map(c -> new TexCompletion.Entry(c.key(), c.title(), c.key(), c.linked() ? 1 : 0)).toList());
        code.addEventFilter(KeyEvent.KEY_PRESSED, this::tableKeys);
        code.addEventFilter(KeyEvent.KEY_PRESSED, this::enter);
        code.addEventFilter(javafx.scene.input.DragEvent.DRAG_OVER, this::dragOver);
        code.addEventFilter(javafx.scene.input.DragEvent.DRAG_DROPPED, e -> {
            List<Path> dropped = pictures(e.getDragboard());
            if (dropped.isEmpty()) {
                return;
            }
            hideDropBar();
            dropPictures(dropped, code.hit(e.getX(), e.getY()).getInsertionIndex());
            e.setDropCompleted(true);
            e.consume();
        });
        code.addEventFilter(javafx.scene.input.DragEvent.DRAG_EXITED, e -> hideDropBar());
        code.addEventFilter(javafx.scene.input.DragEvent.DRAG_DONE, e -> hideDropBar());
        // A long line goes on below, broken at the width of the editor; only real lines are numbered.
        code.setWrapText(true);
        code.addEventFilter(KeyEvent.KEY_PRESSED, this::homeAndEnd);
        code.addEventFilter(KeyEvent.KEY_PRESSED, this::indentKeys);
        // Typing an \end puts it under its \begin.
        code.plainTextChanges().subscribe(change -> {
            if (change.getInserted().length() == 1 && !change.getInserted().equals("\n")) {
                Platform.runLater(this::alignEnd);
            }
        });
        code.setLineHighlighterFill(Palette.alpha(Palette.SELECTED, 0.45));
        code.setOnMouseClicked(e -> {
            if (e.isShortcutDown() && e.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                showOnPaper(code.getCurrentParagraph());
            }
        });
        pdf.setOnPoint(this::showSource);

        code.textProperty().addListener((o, a, text) -> {
            code.setStyleSpans(0, highlight(text));
            status.setText("Editando…");
            typingPause.playFromStart();
            Platform.runLater(this::suggestLinks);
        });
        code.setStyleSpans(0, highlight(code.getText()));
        typingPause.setOnFinished(e -> {
            if (saveNow()) {
                status.setText("Salvo");
            }
        });

        Button close = toolButton(Icons.icon("close", 14), "Fechar a nota");
        close.setOnAction(e -> {
            saveNow();
            onClose.run();
        });
        Button compileButton = new Button("Compilar");
        compileButton.getStyleClass().add("compile-button");
        compileButton.setTooltip(new javafx.scene.control.Tooltip("Compilar (Ctrl S)"));
        compileButton.setOnAction(e -> saveAndCompile());
        addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (Shortcuts.matches(Shortcuts.COMPILE, e)) {
                saveAndCompile();
                e.consume();
            } else if (Shortcuts.matches(Shortcuts.BOLD, e) && code.isFocused()) {
                bold();
                e.consume();
            } else if (Shortcuts.matches(Shortcuts.ITALIC, e) && code.isFocused()) {
                italic();
                e.consume();
            }
        });
        ToggleButton reading = new ToggleButton();
        reading.setGraphic(Icons.icon("eye", 16));
        reading.getStyleClass().add("icon-button");
        reading.setTooltip(new javafx.scene.control.Tooltip("Só leitura"));
        reading.setOnAction(e -> setReading(reading.isSelected()));
        // The paper beside the code can be put away, to see only the note.
        ToggleButton paperButton = new ToggleButton();
        paperButton.setGraphic(Icons.icon("panel", 16));
        paperButton.getStyleClass().add("icon-button");
        paperButton.setTooltip(new javafx.scene.control.Tooltip("Mostrar o PDF ao lado"));
        paperButton.setSelected(true);
        paperButton.setOnAction(e -> {
            paperHidden = !paperButton.isSelected();
            arrange();
        });

        // As in the screens: a tab with the file's name, then a toolbar over the code.
        Label fileName = new Label(texFile.get().getFileName().toString(), Icons.icon("file", 14));
        fileName.getStyleClass().add("file-tab");
        fileName.setGraphicTextGap(8);
        Pane tabSpace = new Pane();
        HBox.setHgrow(tabSpace, Priority.ALWAYS);
        HBox tabs = new HBox(fileName, tabSpace, close);
        tabs.setAlignment(Pos.CENTER_LEFT);
        tabs.getStyleClass().add("file-tabs");

        Button undo = toolButton(Icons.icon("undo", 16), "Desfazer (Ctrl Z)");
        undo.setOnAction(e -> code.undo());
        Button redo = toolButton(Icons.icon("redo", 16), "Refazer (Ctrl Y)");
        redo.setOnAction(e -> code.redo());
        Button bold = toolButton(glyph("B", "tool-bold"), "Negrito");
        bold.setOnAction(e -> bold());
        Button italic = toolButton(glyph("I", "tool-italic"), "Itálico");
        italic.setOnAction(e -> italic());
        Button headings = toolButton(glyph("H", "tool-bold"), "Títulos");
        headings.getStyleClass().add("headings-button");
        headings.setOnAction(e -> showHeadings(headings));
        Button inlineMath = toolButton(glyph("$", "tool-glyph"), "Matemática no texto");
        inlineMath.setOnAction(e -> wrapSelection("$", "$"));
        Button displayMath = toolButton(glyph("∑", "tool-glyph"), "Matemática em destaque");
        displayMath.setOnAction(e -> {
            if (markdown) {
                wrapSelection("$$\n  ", "\n$$");
            } else {
                wrapSelection("\\[\n  ", "\n\\]");
            }
        });
        Button figure = toolButton(Icons.icon("image", 16), "Inserir figura");
        figure.setOnAction(e -> insertFigure());
        Button cite = toolButton(Icons.icon("quote", 16), "Inserir citação");
        cite.setOnAction(e -> showCitations(menu -> menu.show(cite, javafx.geometry.Side.BOTTOM, 0, 2)));
        Button link = toolButton(Icons.icon("link", 16), "Ligar a outra nota");
        link.setOnAction(e -> {
            code.insertText(code.getCaretPosition(), linkStart());
            code.requestFocus();
        });
        Button list = toolButton(Icons.icon("list", 16), "Lista");
        list.setOnAction(e -> list());
        Button table = toolButton(Icons.icon("grid", 16), "Tabela");
        table.setOnAction(e -> showTablePicker(table));
        Pane toolSpace = new Pane();
        HBox.setHgrow(toolSpace, Priority.ALWAYS);
        HBox tools = new HBox(2, undo, redo, divider(), headings, bold, italic, divider(), inlineMath, displayMath,
                divider(), list, table, link, figure, cite, toolSpace, paperButton, reading, compileButton);
        if (markdown) {
            // As a .tex (D-80): the text saves itself, the paper changes with Compilar or Ctrl S.
            // Citations are written by hand, as [@key].
            tools.getChildren().remove(cite);
        }
        tools.setAlignment(Pos.CENTER_LEFT);
        tools.getStyleClass().add("note-toolbar");

        vimStatus.getStyleClass().add("vim-status");
        vimStatus.setMaxWidth(Double.MAX_VALUE);
        // The drop indicator lives on a layer of its own above the text, out of the way of the mouse.
        dropBar.getStyleClass().add("drop-indicator");
        dropBar.setManaged(false);
        dropBar.setVisible(false);
        dropLayer.setMouseTransparent(true);
        dropLayer.setPickOnBounds(false);
        javafx.scene.layout.StackPane codeLayer = new javafx.scene.layout.StackPane(codeScroll, dropLayer);
        editorColumn = new VBox(tabs, tools, codeLayer, vimStatus);
        VBox.setVgrow(codeLayer, Priority.ALWAYS);
        installVim();
        editorColumn.getStyleClass().add("note-editor");

        // The state of the compilation floats over the paper, at its top left.
        status.getStyleClass().add("status-pill");
        if (markdown) {
            markdownPaper = new MarkdownPaper(cacheFolder.getParent() == null ? null : cacheFolder.getParent().resolve("katex"),
                    texFile.get().toAbsolutePath().getParent());
            markdownPaper.setOnLine(this::showMarkdownLine);
            markdownPaper.setOnNote(name -> onNoteLink.accept(name));
            markdownPaper.setOnOpen(address -> onOpenLink.accept(address));
        }
        paper = new StackPane(markdown ? markdownPaper : pdf, status);
        StackPane.setAlignment(status, Pos.TOP_LEFT);
        StackPane.setMargin(status, new Insets(16, 0, 0, 24));
        status.setMouseTransparent(true);
        status.visibleProperty().bind(status.textProperty().isNotEmpty());

        editorSide = new StackPane(editorColumn);
        split.setOrientation(Orientation.HORIZONTAL);
        split.getStyleClass().add("note-split");
        setCenter(split);

        if (markdown) {
            // The paper of a .md is always there: it is made from the text, with no compiling.
            hasPdf = true;
            renderPaper();
        } else {
            Path existing = pdfPath();
            if (Files.exists(existing)) {
                pdf.show(existing);
                hasPdf = true;
            }
        }
        arrange();
    }

    /** The editor and the status pill, which floats here while there is no paper beside it. */
    private StackPane editorSide;
    /** Whether a compiled PDF shows; until then the editor takes the whole width. */
    private boolean hasPdf;
    private boolean reading;
    /** The paper put away with its button: the code takes the whole width. */
    private boolean paperHidden;

    /** For tests: whether the paper of the PDF is beside the editor or alone. */
    boolean paperShown() {
        return split.getItems().contains(paper);
    }

    /**
     * Reading shows the paper alone; else the editor, with the paper beside it once there is a PDF
     * and it was not put away.
     */
    private void arrange() {
        boolean beside = hasPdf && !paperHidden;
        boolean withPaper = reading || beside;
        Pane home = withPaper ? paper : editorSide;
        if (status.getParent() != home) {
            ((Pane) status.getParent()).getChildren().remove(status);
            home.getChildren().add(status);
            StackPane.setAlignment(status, withPaper ? Pos.TOP_LEFT : Pos.BOTTOM_RIGHT);
            StackPane.setMargin(status, withPaper ? new Insets(16, 0, 0, 24) : new Insets(0, 24, 36, 0));
        }
        List<javafx.scene.Node> items = reading ? List.of(paper) : beside ? List.of(editorSide, paper) : List.of(editorSide);
        if (!split.getItems().equals(items)) {
            split.getItems().setAll(items);
        }
    }

    // Modo Vim (D-108)

    /** Whether the notes open in the Vim mode: Configurações › Editor. */
    private static volatile boolean vimOn;

    public static boolean vimOn() {
        return vimOn;
    }

    public static void setVimOn(boolean on) {
        vimOn = on;
    }

    private final Label vimStatus = new Label();
    private final Runnable closer;
    private Vim vim;

    /**
     * The keys go to the Vim engine before the editor sees them; in the insert mode only Esc is
     * taken, and only when the autocomplete list is not open, so the editor works as always.
     */
    private void installVim() {
        vim = new Vim(new Vim.Host() {
            @Override
            public String text() {
                return code.getText();
            }

            @Override
            public int caret() {
                return code.getCaretPosition();
            }

            @Override
            public void moveTo(int position) {
                code.moveTo(Math.max(0, Math.min(position, code.getLength())));
                code.requestFollowCaret();
            }

            @Override
            public void select(int anchor, int caret) {
                code.selectRange(anchor, caret);
                code.requestFollowCaret();
            }

            @Override
            public void replace(int start, int end, String text) {
                code.replaceText(start, end, text);
            }

            @Override
            public void undo() {
                code.undo();
            }

            @Override
            public void redo() {
                code.redo();
            }

            @Override
            public void breakUndo() {
                code.getUndoManager().preventMerge();
            }

            @Override
            public String clipboard() {
                javafx.scene.input.Clipboard clipboard = javafx.scene.input.Clipboard.getSystemClipboard();
                return clipboard.hasString() ? clipboard.getString() : null;
            }

            @Override
            public void setClipboard(String text) {
                javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
                content.putString(text);
                javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
            }

            @Override
            public void command(String command) {
                switch (command) {
                    case "w" -> saveAndCompile();
                    case "q", "q!" -> {
                        saveNow();
                        closer.run();
                    }
                    case "wq", "x" -> {
                        saveAndCompile();
                        closer.run();
                    }
                    default -> status.setText("Comando desconhecido: " + command);
                }
            }

            @Override
            public void shown(Vim.Mode mode, String text) {
                vimStatus.setText(text);
                code.pseudoClassStateChanged(VIM_BLOCK, mode != Vim.Mode.INSERT);
            }
        });
        addEventFilter(KeyEvent.KEY_PRESSED, this::vimPressed);
        addEventFilter(KeyEvent.KEY_TYPED, this::vimTyped);
        vimChanged();
    }

    private static final javafx.css.PseudoClass VIM_BLOCK = javafx.css.PseudoClass.getPseudoClass("vim-block");

    /** The setting changed: the status bar shows or hides, and the editor starts in the normal mode. */
    public void vimChanged() {
        vimStatus.setVisible(vimOn);
        vimStatus.setManaged(vimOn);
        if (vimOn) {
            vim.reset();
        } else {
            code.pseudoClassStateChanged(VIM_BLOCK, false);
        }
    }

    Vim vim() {
        return vim;
    }

    private void vimPressed(KeyEvent e) {
        if (!vimOn || !code.isFocused()) {
            return;
        }
        String key = switch (e.getCode()) {
            case ESCAPE -> "<Esc>";
            case ENTER -> "<CR>";
            case BACK_SPACE -> "<BS>";
            default -> null;
        };
        if (e.isShortcutDown() && e.getCode() == javafx.scene.input.KeyCode.R && !e.isShiftDown()) {
            key = "<C-r>";
        }
        if (vim.mode() == Vim.Mode.INSERT) {
            // Esc closes the autocomplete first; Enter and Backspace stay the editor's, only noted for ".".
            if ("<Esc>".equals(key) && (completer.showing() || suggestions.isShowing())) {
                return;
            }
            if (key != null && vim.key(key)) {
                e.consume();
            }
            return;
        }
        if (key != null) {
            vim.key(key);
            e.consume();
        } else if (!e.isShortcutDown() && !e.isAltDown()
                && (e.getCode() == javafx.scene.input.KeyCode.TAB || e.getCode() == javafx.scene.input.KeyCode.DELETE)) {
            // Outside the insert mode the text changes only through Vim.
            if (e.getCode() == javafx.scene.input.KeyCode.DELETE) {
                vim.key("x");
            }
            e.consume();
        }
    }

    private void vimTyped(KeyEvent e) {
        if (!vimOn || !code.isFocused()) {
            return;
        }
        String typed = e.getCharacter();
        boolean printable = typed != null && typed.length() == 1 && typed.charAt(0) >= ' ' && typed.charAt(0) != 127
                && !e.isShortcutDown();
        if (vim.mode() == Vim.Mode.INSERT) {
            if (printable) {
                vim.key(typed);
            }
            return;
        }
        if (printable) {
            vim.key(typed);
        }
        e.consume();
    }

    private HBox findBar;
    private javafx.scene.control.TextField findField;
    private final Label findCount = new Label();

    /** Ctrl F while writing: a bar over the code that finds text in the note. */
    public void showFind() {
        if (findBar == null) {
            findField = new javafx.scene.control.TextField();
            findField.setPromptText("Buscar na nota");
            findField.setPrefWidth(260);
            findField.textProperty().addListener((o, before, now) -> findNext(false, true));
            findField.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER) {
                    findNext(e.isShiftDown(), false);
                    e.consume();
                } else if (e.getCode() == KeyCode.ESCAPE) {
                    hideFind();
                    e.consume();
                }
            });
            findCount.getStyleClass().add("row-detail");
            Button close = toolButton(Icons.icon("close", 12), "Fechar a busca (Esc)");
            close.setOnAction(e -> hideFind());
            findBar = new HBox(8, Icons.icon("search", 14), findField, findCount, close);
            findBar.setAlignment(Pos.CENTER_LEFT);
            findBar.getStyleClass().add("find-bar");
        }
        if (!editorColumn.getChildren().contains(findBar)) {
            editorColumn.getChildren().add(2, findBar);
        }
        String selected = code.getSelectedText();
        if (!selected.isEmpty() && !selected.contains("\n")) {
            findField.setText(selected);
        }
        findField.requestFocus();
        findField.selectAll();
    }

    private void hideFind() {
        editorColumn.getChildren().remove(findBar);
        code.requestFocus();
    }

    /**
     * Selects the next match, ignoring case; Shift goes back. Typing searches again from the
     * start of the current selection, so the match grows with the word.
     */
    private void findNext(boolean backwards, boolean fromSelection) {
        String query = findField.getText();
        if (query.isEmpty()) {
            findCount.setText("");
            return;
        }
        String text = code.getText().toLowerCase(java.util.Locale.ROOT);
        String wanted = query.toLowerCase(java.util.Locale.ROOT);
        int count = 0;
        for (int i = text.indexOf(wanted); i >= 0; i = text.indexOf(wanted, i + 1)) {
            count++;
        }
        if (count == 0) {
            findCount.setText("nada encontrado");
            return;
        }
        int from = fromSelection ? code.getSelection().getStart() : code.getSelection().getEnd();
        int found;
        if (backwards) {
            found = text.lastIndexOf(wanted, Math.max(0, code.getSelection().getStart() - 1));
            if (found < 0) {
                found = text.lastIndexOf(wanted);
            }
        } else {
            found = text.indexOf(wanted, from);
            if (found < 0) {
                found = text.indexOf(wanted);
            }
        }
        code.selectRange(found, found + wanted.length());
        code.requestFollowCaret();
        int index = 0;
        for (int i = text.indexOf(wanted); i >= 0 && i <= found; i = text.indexOf(wanted, i + 1)) {
            index++;
        }
        findCount.setText(index + " de " + count);
    }

    private static Button toolButton(javafx.scene.Node graphic, String tip) {
        Button button = new Button();
        button.setGraphic(graphic);
        button.getStyleClass().add("icon-button");
        button.setTooltip(new javafx.scene.control.Tooltip(tip));
        button.setAccessibleText(tip);
        button.setFocusTraversable(false);
        return button;
    }

    private static Label glyph(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }

    private static javafx.scene.layout.Region divider() {
        javafx.scene.layout.Region divider = new javafx.scene.layout.Region();
        divider.getStyleClass().add("bar-divider");
        HBox.setMargin(divider, new Insets(0, 6, 0, 6));
        return divider;
    }

    /** Puts the command around the selected text, or leaves the cursor inside an empty one. */
    private static final String LETTERS = "\\renewcommand{\\labelenumi}{\\alph{enumi})}";
    private static final java.util.regex.Pattern LIST_TAG = java.util.regex.Pattern.compile(
            "\\\\(begin|end)\\{(itemize|enumerate)\\}");

    /**
     * The list button: outside a list it starts one; inside a list it changes its kind, from bullets
     * to numbers, to letters (a, b, c) and back to bullets.
     */
    private void list() {
        if (markdown) {
            apply(MarkdownEdits.list(code.getText(), code.getSelection().getStart(), code.getSelection().getEnd()));
            return;
        }
        String text = code.getText();
        int caret = code.getCaretPosition();
        java.util.Deque<java.util.regex.MatchResult> open = new java.util.ArrayDeque<>();
        java.util.regex.Matcher tag = LIST_TAG.matcher(text);
        while (tag.find() && tag.start() < caret) {
            if (tag.group(1).equals("begin")) {
                open.push(tag.toMatchResult());
            } else if (!open.isEmpty()) {
                open.pop();
            }
        }
        if (open.isEmpty()) {
            wrapSelection("\\begin{itemize}\n  \\item ", "\n\\end{itemize}");
            return;
        }
        java.util.regex.MatchResult begin = open.peek();
        // The end that closes it: the first end after the caret at the same depth.
        int depth = 0;
        java.util.regex.MatchResult end = null;
        tag = LIST_TAG.matcher(text);
        tag.region(begin.end(), text.length());
        while (tag.find()) {
            if (tag.group(1).equals("begin")) {
                depth++;
            } else if (depth == 0) {
                end = tag.toMatchResult();
                break;
            } else {
                depth--;
            }
        }
        if (end == null) {
            return;
        }
        boolean letters = text.startsWith(LETTERS, begin.end());
        String kind = begin.group(2);
        String nextKind = kind.equals("itemize") ? "enumerate" : letters ? "itemize" : "enumerate";
        String nextHead = "\\begin{" + nextKind + "}"
                + (kind.equals("enumerate") && !letters ? LETTERS : "");
        int headEnd = begin.end() + (letters ? LETTERS.length() : 0);
        code.replaceText(end.start(), end.end(), "\\end{" + nextKind + "}");
        code.replaceText(begin.start(), headEnd, nextHead);
        code.moveTo(Math.max(0, caret + nextHead.length() - (headEnd - begin.start())));
        code.requestFocus();
    }

    private void wrapSelection(String before, String after) {
        var selection = code.getSelection();
        apply(TexEdits.wrap(code.getText(), selection.getStart(), selection.getEnd(), before, after));
    }

    /** Applies an edit worked out on the text as one step of undo. */
    private void apply(TexEdits.Edit edit) {
        code.getUndoManager().preventMerge();
        if (edit.start() != edit.end() || !edit.text().isEmpty()) {
            code.replaceText(edit.start(), edit.end(), edit.text());
        }
        code.selectRange(edit.selectStart(), edit.selectEnd());
        code.getUndoManager().preventMerge();
        code.requestFollowCaret();
        code.requestFocus();
    }

    /**
     * A work the note can cite: its BibTeX key, and the title shown in the list.
     *
     * @param linked whether it is in the card's bibliography, listed first
     */
    public record Citation(String key, String title, String detail, boolean linked) {

        public Citation(String key, String title, String detail) {
            this(key, title, detail, false);
        }
    }

    private Supplier<Path> imagePicker = this::chooseImage;
    private Supplier<List<Citation>> citations = List::of;
    private java.util.function.Consumer<Citation> cited = citation -> {
    };
    private java.util.function.BiConsumer<String, Path> bibliography = (source, folder) -> {
    };

    /** A work was picked in Inserir citação. */
    public void setOnCited(java.util.function.Consumer<Citation> handler) {
        cited = handler;
    }

    /** Called before each compilation with the text and the folder where its .bib goes. */
    public void setBibliography(java.util.function.BiConsumer<String, Path> writer) {
        bibliography = writer;
    }

    /** Where the pictures of Inserir figura come from; by default, a file dialog. */
    public void setImagePicker(Supplier<Path> picker) {
        imagePicker = picker;
    }

    /** The works Inserir citação lists: the card's bibliography first, then the Biblioteca. */
    public void setCitations(Supplier<List<Citation>> source) {
        citations = source;
    }

    private Path chooseImage() {
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Imagens",
                "*.png", "*.jpg", "*.jpeg", "*.pdf", "*.eps", "*.svg"));
        java.io.File file = chooser.showOpenDialog(getScene() == null ? null : getScene().getWindow());
        return file == null ? null : file.toPath();
    }

    /** The headings, each written at its own size. */
    private void showHeadings(javafx.scene.Node under) {
        ContextMenu menu = new ContextMenu();
        if (markdown) {
            double[] mdSizes = {13, 19, 17, 15, 13};
            List<String> labels = MarkdownEdits.headingLabels();
            for (int level = 0; level < labels.size(); level++) {
                Label label = new Label(labels.get(level));
                label.setStyle("-fx-font-size: " + mdSizes[level] + "px;" + (level == 0 ? "" : " -fx-font-weight: bold;"));
                MenuItem item = new MenuItem(null, label);
                item.getStyleClass().add("heading-item");
                int chosen = level;
                item.setOnAction(e -> {
                    var selection = code.getSelection();
                    apply(MarkdownEdits.heading(code.getText(), selection.getStart(), selection.getEnd(), chosen));
                });
                menu.getItems().add(item);
            }
            menu.show(under, javafx.geometry.Side.BOTTOM, 0, 2);
            return;
        }
        double[] sizes = {13, 19, 17, 15, 13, 12};
        for (TexEdits.Heading heading : TexEdits.Heading.values()) {
            Label label = new Label(heading.label());
            label.setStyle("-fx-font-size: " + sizes[heading.ordinal()] + "px;"
                    + (heading == TexEdits.Heading.TEXT ? "" : " -fx-font-weight: bold;"));
            MenuItem item = new MenuItem(null, label);
            item.getStyleClass().add("heading-item");
            item.setOnAction(e -> {
                var selection = code.getSelection();
                apply(TexEdits.heading(code.getText(), selection.getStart(), selection.getEnd(), heading));
            });
            menu.getItems().add(item);
        }
        menu.show(under, javafx.geometry.Side.BOTTOM, 0, 2);
    }

    /**
     * Inserir figura: the picture is copied into the card's folder (named like the note, made if
     * missing) and a figure goes in at the cursor, with the cursor in its caption.
     */
    void insertFigure() {
        Path picture = imagePicker.get();
        if (picture == null) {
            return;
        }
        try {
            String copied = copyIntoCard(picture);
            String label = copied.substring(0, copied.lastIndexOf('.'));
            if (markdown) {
                apply(MarkdownEdits.figure(code.getText(), code.getCaretPosition(), pictureFolder() + "/" + copied, label));
                return;
            }
            apply(TexEdits.figure(code.getText(), code.getCaretPosition(), copied, label));
        } catch (IOException e) {
            status.setText("Não foi possível copiar a imagem: " + e.getMessage());
        }
    }

    /** Copies a picture into the card's folder, with a number added when the name is taken; returns its name. */
    private String copyIntoCard(Path picture) throws IOException {
        Path tex = texFile.get();
        String name = tex.getFileName().toString();
        Path folder = tex.resolveSibling(NoteFormat.stem(name));
        Files.createDirectories(folder);
        java.util.Set<String> taken = new java.util.HashSet<>();
        try (var files = Files.list(folder)) {
            files.forEach(f -> taken.add(f.getFileName().toString()));
        }
        String copied = TexEdits.imageName(picture.getFileName().toString(), taken);
        Files.copy(picture, folder.resolve(copied));
        return copied;
    }

    private static List<Path> pictures(javafx.scene.input.Dragboard board) {
        if (!board.hasFiles()) {
            return List.of();
        }
        return board.getFiles().stream().map(java.io.File::toPath)
                .filter(p -> Files.isRegularFile(p) && TexEdits.picture(p.getFileName().toString())).toList();
    }

    /** Near the top or the bottom edge, the text scrolls by this much at each move of the drag. */
    private static final double DRAG_EDGE = 28;
    private static final double DRAG_STEP = 18;

    /**
     * While pictures are dragged over the text, a bar in the accent color stands at the character
     * under the mouse, where they will go; near the top or the bottom edge, the text scrolls.
     */
    private void dragOver(javafx.scene.input.DragEvent e) {
        if (pictures(e.getDragboard()).isEmpty()) {
            return;
        }
        e.acceptTransferModes(javafx.scene.input.TransferMode.COPY);
        dragOverAt(e.getX(), e.getY());
        e.consume();
    }

    /** The mouse of a drag of pictures at that point of the text. */
    void dragOverAt(double x, double y) {
        if (y < DRAG_EDGE) {
            code.scrollYBy(-DRAG_STEP);
        } else if (y > code.getHeight() - DRAG_EDGE) {
            code.scrollYBy(DRAG_STEP);
        }
        code.layout();
        showDropBar(code.hit(x, y).getInsertionIndex());
    }

    /** The bar at that place of the text: on the line seen there, with visual wrap and scrolling. */
    void showDropBar(int at) {
        code.moveTo(at);
        Optional<javafx.geometry.Bounds> caret = code.getCaretBounds();
        if (caret.isEmpty()) {
            hideDropBar();
            return;
        }
        javafx.geometry.Bounds local = dropLayer.screenToLocal(caret.get());
        if (local == null) {
            hideDropBar();
            return;
        }
        dropBar.resizeRelocate(Math.round(local.getMinX()), local.getMinY(), 2, Math.max(12, local.getHeight()));
        dropBar.setVisible(true);
    }

    void hideDropBar() {
        dropBar.setVisible(false);
    }

    /** For tests: the drop indicator, in the coordinates of the layer above the text. */
    javafx.scene.layout.Region dropBar() {
        return dropBar;
    }

    /** For tests: the layer that holds the drop indicator. */
    Pane dropLayer() {
        return dropLayer;
    }

    /** The pictures dropped go into the card's folder, and a figure for each goes in where they fell. */
    void dropPictures(List<Path> dropped, int at) {
        List<String[]> written = new java.util.ArrayList<>();
        try {
            for (Path picture : dropped) {
                String copied = copyIntoCard(picture);
                written.add(new String[]{copied, copied.substring(0, copied.lastIndexOf('.'))});
            }
        } catch (IOException ex) {
            status.setText("Não foi possível copiar a imagem: " + ex.getMessage());
        }
        if (written.isEmpty()) {
            return;
        }
        if (markdown) {
            int caret = at;
            String text = code.getText();
            StringBuilder all = new StringBuilder();
            for (String[] picture : written) {
                TexEdits.Edit one = MarkdownEdits.figure(text.substring(0, caret) + all, caret + all.length(),
                        pictureFolder() + "/" + picture[0], picture[1]);
                all.append(one.text());
            }
            apply(new TexEdits.Edit(at, at, all.toString(), at + all.length(), at + all.length()));
            return;
        }
        TexEdits.WithFields figures = TexEdits.figures(code.getText(), at, written);
        apply(figures.edit());
        completer.setFields(figures.fields());
    }

    /** Inserir citação: the works linked to the card and those of the Biblioteca, by their key. */
    private void showCitations(java.util.function.Consumer<ContextMenu> place) {
        ContextMenu menu = new ContextMenu();
        boolean afterLinked = false;
        for (Citation citation : citations.get()) {
            if (citation.linked()) {
                afterLinked = true;
            } else if (afterLinked) {
                // The card's own works above, the rest of the Biblioteca below.
                menu.getItems().add(new javafx.scene.control.SeparatorMenuItem());
                afterLinked = false;
            }
            Label title = new Label(citation.title());
            Label detail = new Label(citation.key() + (citation.detail() == null ? "" : "  ·  " + citation.detail()));
            detail.getStyleClass().add("label-text");
            MenuItem item = new MenuItem(null, new VBox(1, title, detail));
            item.setOnAction(e -> {
                var selection = code.getSelection();
                apply(TexEdits.cite(code.getText(), selection.getStart(), selection.getEnd(), citation.key()));
                cited.accept(citation);
            });
            menu.getItems().add(item);
        }
        if (menu.getItems().isEmpty()) {
            MenuItem none = new MenuItem("Nenhuma obra");
            none.setDisable(true);
            menu.getItems().add(none);
        }
        place.accept(menu);
    }

    /** For tests: the text being edited, and where the cursor is. */
    String text() {
        return code.getText();
    }

    int caret() {
        return code.getCaretPosition();
    }

    void select(int start, int end) {
        code.selectRange(start, end);
    }

    /** Right after "\\nota{", offers the notes of the track and writes the chosen one. */
    private void suggestLinks() {
        int caret = code.getCaretPosition();
        String before = code.getText(0, caret);
        if (!before.endsWith(linkStart())) {
            suggestions.hide();
            return;
        }
        suggestions.getItems().clear();
        for (NoteLinks.Target target : linkTargets.get()) {
            MenuItem item = new MenuItem(target.title() + "  ·  " + target.name());
            item.setOnAction(e -> code.insertText(code.getCaretPosition(), markdown
                    ? target.name() + (target.title().equals(target.name()) ? "" : "|" + target.title()) + "]]"
                    : target.name() + "}{" + NoteDocument.titleInTex(target.title()) + "}"));
            suggestions.getItems().add(item);
        }
        code.getCaretBounds().ifPresent(bounds -> {
            if (!suggestions.getItems().isEmpty()) {
                suggestions.show(code, bounds.getMinX(), bounds.getMaxY());
            }
        });
    }

    public Path texFile() {
        return texFile.get();
    }

    /** What starts a reference to another note: \\nota{ in a .tex, [[ in a .md. */
    private String linkStart() {
        return markdown ? "[[" : LINK_START;
    }

    private org.fxmisc.richtext.model.StyleSpans<java.util.Collection<String>> highlight(String text) {
        return markdown ? MarkdownHighlighter.styles(text) : TexHighlighter.styles(text);
    }

    private void bold() {
        if (markdown) {
            wrapSelection("**", "**");
        } else {
            wrapSelection("\\textbf{", "}");
        }
    }

    private void italic() {
        if (markdown) {
            wrapSelection("*", "*");
        } else {
            wrapSelection("\\textit{", "}");
        }
    }

    /** The folder of the note's pictures, named as the note, as the .md writes it. */
    private String pictureFolder() {
        return NoteFormat.stem(texFile.get().getFileName().toString());
    }

    /** The paper of the .md, made again from the text in the editor. */
    private void renderPaper() {
        if (markdownPaper != null) {
            markdownPaper.show(title.get(), code.getText());
        }
    }

    /** A double click on the paper of the .md: the cursor goes to the line of that block (counted from 0). */
    private void showMarkdownLine(int line) {
        showLine(line + 1);
    }

    /** Whether this is a .md note, whose paper is HTML. */
    public boolean markdown() {
        return markdown;
    }

    /** A click on [[name]] on the paper of a .md. */
    public void setOnNoteLink(java.util.function.Consumer<String> handler) {
        onNoteLink = handler;
    }

    /** A click on a link to a page or a file on the paper of a .md. */
    public void setOnOpenLink(java.util.function.Consumer<String> handler) {
        onOpenLink = handler;
    }

    /**
     * The file changed outside the app. If the text there differs from what is being edited,
     * asks whether to reload it or keep this version (D-63).
     */
    public void externalChange() {
        String raw;
        try {
            raw = Files.readString(texFile.get(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            status.setText("A nota não está mais no disco.");
            return;
        }
        // The app's own save, seen by the watcher a moment later: the text typed since then is not a conflict.
        if (raw.equals(known) || conflict != null) {
            return;
        }
        String onDisk = markdown ? raw.strip() : NoteDocument.source(raw);
        if (onDisk.equals(code.getText().strip())) {
            known = raw;
            return;
        }
        typingPause.stop();
        var alert = new AppDialog(
                getScene() == null ? null : getScene().getWindow(), "Nota alterada por fora");
        alert.text("A nota foi alterada fora do app. Recarregar a versão do disco ou manter a que está aqui?");
        alert.button("keep", "Manter a minha versão", AppDialog.Kind.SECONDARY);
        alert.button("reload", "Recarregar", AppDialog.Kind.PRIMARY);
        conflict = alert;
        java.util.function.Consumer<String> answered = result -> {
            conflict = null;
            if ("reload".equals(result)) {
                String latest = raw;
                try {
                    latest = Files.readString(texFile.get(), StandardCharsets.UTF_8);
                } catch (IOException ignored) {
                    // the version read before stays
                }
                known = latest;
                code.replaceText(markdown ? latest : NoteDocument.source(latest));
                typingPause.stop();
                status.setText("Recarregada do disco");
                if (markdown) {
                    renderPaper();
                }
            } else if ("keep".equals(result)) {
                known = null;
                saveNow();
                status.setText("Mantida a sua versão");
            } else {
                // Esc or the x: nothing is chosen, so nothing is written; the next save asks again.
                status.setText("A nota mudou fora do app: nada foi gravado");
            }
        };
        // Not waited for: the change is seen from an animation, where a dialog cannot block.
        javafx.application.Platform.runLater(() -> {
            if (conflict == alert && !alert.isShowing()) {
                alert.show(answered);
            }
        });
    }

    /** The file as the app last read or wrote it: a change seen with this text is the app's own. */
    private String known;
    /** The question about a change from outside, while it is open: one at a time for the note. */
    private AppDialog conflict;

    /** For tests: the question about a change from outside, or null. */
    AppDialog conflict() {
        return conflict;
    }

    /** Reading shows the paper alone, saved and compiled from what is in the editor now. */
    private void setReading(boolean reading) {
        this.reading = reading;
        arrange();
        if (reading) {
            saveAndCompile();
        }
    }

    private Runnable onSaved = () -> {
    };

    /** Told each time the note is written with something new, so what depends on its text can follow. */
    public void setOnSaved(Runnable action) {
        onSaved = action;
    }

    private BooleanSupplier cardExists = () -> true;

    /** Whether the card of the note is still in the vault: the note of a card deleted is never written again. */
    public void setCardExists(BooleanSupplier exists) {
        cardExists = exists;
    }

    /**
     * Writes the note. Called when closing, since the pause may not have ended.
     *
     * @return whether the file now holds what is in the editor: not when the note changed outside
     * and the user is asked first, when its card was deleted, or when the disk failed
     */
    public boolean saveNow() {
        return save(true);
    }

    /**
     * Writes what was typed without telling the app, so that nothing else changes with it: before
     * its card is taken away, the note goes as it is.
     */
    public boolean saveQuietly() {
        return save(false);
    }

    /** Whether the user is being asked which version of the note stays, after it changed outside. */
    public boolean asking() {
        return conflict != null;
    }

    /**
     * Writes the note as its editor goes away: the tab closes, another view or note takes the
     * center, the app quits. The question about a change from outside is asked only while the note
     * is on screen: when it changed outside and the note leaves before the user could choose, what
     * was typed goes to a copy beside it and the question is not asked any more. The file keeps the
     * version from outside, and neither is lost.
     *
     * @return the copy, when the note changed outside
     * @throws IOException when the copy could not be written either
     */
    public Optional<Path> saveLeaving() throws IOException {
        boolean saved = save(true);
        // Whatever happens, the question goes with the editor: never asked for a note no longer here.
        AppDialog question = conflict;
        conflict = null;
        if (question != null && question.isShowing()) {
            question.answer(null);
        }
        // The note of a card deleted is never written again, not even as a copy; and with nothing
        // typed since the app last read or wrote it, the version from outside is all there is.
        if (saved || question == null || !cardExists.getAsBoolean() || !typedSinceKnown()) {
            return Optional.empty();
        }
        Path copy = copyBeside(texFile.get());
        write(copy, fileText());
        return Optional.of(copy);
    }

    /** Whether the editor holds something the file did not have when the app last read or wrote it. */
    private boolean typedSinceKnown() {
        if (known == null) {
            return true;
        }
        String lastKnown = markdown ? known.strip() : NoteDocument.source(known);
        return !lastKnown.equals(code.getText().strip());
    }

    /** "limites (minha versão).tex", or with a number when that one is taken. */
    private static Path copyBeside(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        for (int n = 1; ; n++) {
            Path copy = file.resolveSibling(base + " (minha versão" + (n == 1 ? "" : " " + n) + ")" + extension);
            if (!Files.exists(copy)) {
                return copy;
            }
        }
    }

    /** The whole file as the editor has it: a .tex with its hidden preamble and title. */
    private String fileText() {
        return markdown ? code.getText() : NoteDocument.compose(preamble.get(), title.get(), code.getText());
    }

    private boolean save(boolean tell) {
        typingPause.stop();
        if (!cardExists.getAsBoolean()) {
            status.setText("O card desta nota foi excluído: nada foi gravado");
            return false;
        }
        Path file = texFile.get();
        try {
            String text = fileText();
            String onDisk = Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : null;
            // Changed outside since the app last read or wrote it: asked first, never written over.
            if (onDisk != null && known != null && !onDisk.equals(known) && !onDisk.equals(text)) {
                if (conflict == null) {
                    externalChange();
                }
                // Taken in without a question when only the hidden part changed: written as usual.
                if (conflict != null || !onDisk.equals(known)) {
                    return false;
                }
            }
            if (!text.equals(onDisk)) {
                write(file, text);
                if (tell) {
                    onSaved.run();
                }
                if (onDisk == null) {
                    status.setText("A nota não estava no disco e foi gravada de novo");
                }
            }
            known = text;
            return true;
        } catch (IOException e) {
            status.setText("Erro ao salvar: " + e.getMessage());
            return false;
        }
    }

    /** Into a file beside it, then moved over: a crash in the middle never leaves the note cut. */
    private static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path temporary = file.resolveSibling("." + file.getFileName() + ".salvando");
        Files.writeString(temporary, text, StandardCharsets.UTF_8);
        try {
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException notHere) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Puts the cursor on the line of the note that made this point of the paper, and marks both.
     * Without the compiler's map, such as in an old PDF, the note stays as it is.
     */
    public void showSource(int page, double x, double y) {
        Optional<SyncTex.Source> source = syncTex().flatMap(map -> map.source(page, x, y));
        if (source.isEmpty()) {
            return;
        }
        List<String> compiled = compiledLines();
        int line = TexEdits.sameLine(compiled, source.get().line() - 1 - compiledHeader, currentLines());
        code.moveTo(line, 0);
        code.showParagraphAtCenter(line);
        code.setLineHighlighterOn(true);
        code.requestFocus();
        pdf.mark(syncTex().map(map -> map.areas(source.get().file(), source.get().line())).orElse(List.of()));
    }

    /** Puts the cursor on a line of the note, the first one being 1. */
    public void showLine(int number) {
        int line = Math.clamp(number - 1, 0, lineCount() - 1);
        code.moveTo(line, 0);
        code.showParagraphAtCenter(line);
        code.setLineHighlighterOn(true);
        code.requestFocus();
    }

    /** Ctrl and a click in the text: the paper shows where that line is. */
    private void showOnPaper(int paragraph) {
        if (markdown) {
            code.setLineHighlighterOn(true);
            markdownPaper.showLine(paragraph);
            return;
        }
        List<String> compiled = compiledLines();
        int line = TexEdits.sameLine(currentLines(), paragraph, compiled) + 1 + compiledHeader;
        code.setLineHighlighterOn(true);
        pdf.mark(syncTex().map(map -> map.areas(texFile.get().getFileName().toString(), line)).orElse(List.of()));
    }

    private SyncTex syncTex;
    private java.nio.file.attribute.FileTime syncTexTime;
    private int compiledHeader;

    /** The compiler's map, read again when the PDF is another one. */
    private Optional<SyncTex> syncTex() {
        try {
            java.nio.file.attribute.FileTime time = Files.getLastModifiedTime(pdfPath());
            if (!time.equals(syncTexTime)) {
                syncTexTime = time;
                syncTex = SyncTex.beside(pdfPath()).orElse(null);
            }
        } catch (IOException e) {
            syncTex = null;
        }
        return Optional.ofNullable(syncTex);
    }

    /** The lines of the note as the PDF was compiled, without what the app puts before them. */
    private List<String> compiledLines() {
        for (Path file : List.of(TectonicCompiler.textOf(pdfPath()), cacheFolder.resolve(texFile.get().getFileName()))) {
            try {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                compiledHeader = NoteDocument.headerLines(text);
                return text.lines().skip(compiledHeader).toList();
            } catch (IOException e) {
                // an older compilation left only its copy of the note
            }
        }
        compiledHeader = NoteDocument.headerLines(preamble.get(), title.get(), code.getText());
        return currentLines();
    }

    private List<String> currentLines() {
        return List.of(code.getText().split("\n", -1));
    }

    private void saveAndCompile() {
        if (markdown) {
            saveNow();
            status.setText("Salvo");
            renderPaper();
            return;
        }
        saveNow();
        compile();
    }

    private void compile() {
        // Looked up each time: the engine may have been changed in Configurações.
        Optional<TectonicCompiler> compiler = TectonicCompiler.find();
        if (compiler.isEmpty()) {
            status.setText(TectonicCompiler.engine() == TectonicCompiler.Engine.SYSTEM
                    ? "Salvo, mas o TeX da máquina não foi encontrado: nem latexmk nem pdflatex no PATH."
                    : "Salvo, mas o Tectonic não foi encontrado. Ele deve estar em tools/tectonic/ na pasta do projeto.");
            Log.warn("Tectonic procurado em: " + TectonicCompiler.candidates());
            return;
        }
        if (compiling) {
            compileAgain = true;
            return;
        }
        compiling = true;
        status.setText("Compilando…");
        long request = latestCompile.incrementAndGet();
        String content = NoteDocument.compose(preamble.get(), title.get(), code.getText());
        bibliography.accept(code.getText(), cacheFolder);
        Thread.ofVirtual().start(() -> {
            TectonicCompiler.Result result;
            try {
                result = compiler.get().compile(texFile.get(), content, cacheFolder);
            } catch (IOException | InterruptedException e) {
                result = new TectonicCompiler.Result(null, List.of(new TectonicCompiler.Problem(0, e.getMessage())), "");
            }
            TectonicCompiler.Result finished = result;
            Platform.runLater(() -> finish(finished, request));
        });
    }

    private void finish(TectonicCompiler.Result result, long request) {
        compiling = false;
        if (request == latestCompile.get()) {
            clearErrorLines();
            if (result.succeeded()) {
                pdf.show(result.pdf());
                hasPdf = true;
                arrange();
                status.setText("Compilado");
            } else {
                showProblems(result.problems());
            }
        }
        if (compileAgain) {
            compileAgain = false;
            compile();
        }
    }

    private void showProblems(List<TectonicCompiler.Problem> problems) {
        if (problems.isEmpty()) {
            status.setText("Erro na compilação.");
            return;
        }
        int header = NoteDocument.headerLines(preamble.get(), title.get(), code.getText());
        TectonicCompiler.Problem first = problems.getFirst();
        int firstLine = first.line() - header;
        status.setText(firstLine > 0
                ? "Erro na linha " + firstLine + ": " + first.message()
                : first.line() > 0 ? "Erro no preâmbulo da trilha: " + first.message() : "Erro: " + first.message());
        for (TectonicCompiler.Problem problem : problems) {
            int line = problem.line() - header;
            if (line > 0 && line <= lineCount()) {
                code.setParagraphStyle(line - 1, List.of(ERROR_LINE_STYLE));
            }
        }
    }

    private void clearErrorLines() {
        for (int i = 0; i < lineCount(); i++) {
            if (!code.getParagraph(i).getParagraphStyle().isEmpty()) {
                code.setParagraphStyle(i, List.of());
            }
        }
    }

    private int lineCount() {
        return (int) code.getText().chars().filter(c -> c == 10).count() + 1;
    }

    private Path pdfPath() {
        return cacheFolder.resolve(texFile.get().getFileName().toString().replaceFirst("\\.tex$", "") + ".pdf");
    }
}
