package io.github.luanfrombrazil.kvasir.note;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import java.nio.file.Path;

/**
 * The note as paper at the right of the graph: a strip peeking in the corner, which "<" opens
 * beside the graph. Open, its left edge is dragged to make it wider or narrower; dragged thin
 * enough, or with ">", it goes back to peeking; × closes it.
 */
public final class NotePaper extends BorderPane {

    private static final double PEEK_WIDTH = 130;
    private static final double OPEN_WIDTH = 720;
    private static final double MIN_OPEN = 300;

    /** The PDF of a .tex, or null when the paper is the HTML of a .md. */
    private final PdfView pdf;
    private final Button toggle = new Button("<");
    private final Button collapse = new Button(">");
    private final Button action;
    private final Region edge = new Region();
    private boolean open;
    private double openWidth = OPEN_WIDTH;

    /**
     * @param pdfFile the last compiled PDF
     * @param onClose what × does, or null for no ×
     */
    public NotePaper(Path pdfFile, Runnable onEdit, Runnable onClose) {
        this(pdfFile, new Button("Editar"), onEdit, onClose);
    }

    /** The paper of a .md note, its HTML made from the text (4.5). */
    public static NotePaper markdown(MarkdownPaper paper, Runnable onEdit, Runnable onClose) {
        return new NotePaper(null, paper, new Button("Editar"), onEdit, onClose);
    }

    /** A PDF of the graph: the button opens it outside the app, maximize opens it in the reader, × closes the paper. */
    public static NotePaper file(Path pdfFile, Runnable openOutside, Runnable maximize, Runnable close) {
        Button outside = new Button();
        outside.setGraphic(Icons.icon("external", 15));
        outside.getStyleClass().add("icon-button");
        outside.setTooltip(new Tooltip("Abrir fora"));
        NotePaper paper = new NotePaper(pdfFile, outside, openOutside, close);
        paper.pdf.setOnMaximize(maximize);
        return paper;
    }

    /** A PDF made from several notes: it comes open, since it was asked for. */
    public static NotePaper document(Path pdfFile, Runnable openOutside, Runnable close) {
        NotePaper paper = file(pdfFile, openOutside, null, close);
        paper.setOpen(true);
        return paper;
    }

    private NotePaper(Path pdfFile, Button actionButton, Runnable onAction, Runnable onClose) {
        this(new PdfView(), null, actionButton, onAction, onClose);
        pdf.show(pdfFile);
    }

    private NotePaper(PdfView pdfView, Node content, Button actionButton, Runnable onAction, Runnable onClose) {
        pdf = pdfView;
        action = actionButton;
        action.setOnAction(e -> onAction.run());
        toggle.setOnAction(e -> setOpen(true));
        toggle.setTooltip(new Tooltip("Abrir ao lado"));
        collapse.setOnAction(e -> setOpen(false));
        collapse.setTooltip(new Tooltip("Recolher"));
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox bar = new HBox(6, toggle, collapse, action, space);
        if (onClose != null) {
            Button close = new Button();
            close.setGraphic(Icons.icon("close", 14));
            close.getStyleClass().add("icon-button");
            close.setTooltip(new Tooltip("Fechar"));
            close.setOnAction(e -> onClose.run());
            bar.getChildren().add(close);
        }
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(6));
        // The zoom and the save of the PDF go in the middle of this bar, not in a row of their own.
        javafx.scene.layout.StackPane top = new javafx.scene.layout.StackPane(bar);
        if (pdf != null) {
            Node tools = pdf.detachToolbar();
            top.getChildren().add(tools);
            javafx.scene.layout.StackPane.setAlignment(tools, Pos.CENTER);
        }
        top.getStyleClass().add("note-paper-bar");
        setTop(top);
        // The line on its left runs the whole height, past the bar.
        getStyleClass().add("note-paper");
        setCenter(pdf != null ? pdf : content);
        edge.getStyleClass().add("paper-edge");
        edge.setPrefWidth(6);
        edge.setMinWidth(6);
        edge.setCursor(Cursor.H_RESIZE);
        edge.setOnMouseDragged(e -> {
            double width = getWidth() - e.getX();
            if (width < MIN_OPEN) {
                return;
            }
            openWidth = width;
            setWidthTo(width);
        });
        edge.setOnMouseReleased(e -> {
            // Pulled almost closed: back to the strip in the corner.
            if (getWidth() - e.getX() < MIN_OPEN - 60) {
                setOpen(false);
            }
        });
        setOpen(false);
    }

    /** A double click on the paper, to open the note where that point was written (5.9). */
    public void setOnPoint(PdfView.PointHandler handler) {
        if (pdf != null) {
            pdf.setOnPoint(handler);
        }
    }

    private void setOpen(boolean value) {
        open = value;
        // "<" only on the strip; open, ">" takes it back there, and its edge narrows it.
        show(toggle, !open);
        show(collapse, open);
        show(action, open);
        show(edge, open);
        setLeft(open ? edge : null);
        if (pdf != null) {
            pdf.setToolbarVisible(open);
        }
        setWidthTo(open ? openWidth : PEEK_WIDTH);
    }

    private void setWidthTo(double width) {
        setMinWidth(width);
        setPrefWidth(width);
        setMaxWidth(width);
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }
}
