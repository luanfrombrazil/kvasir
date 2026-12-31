package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Os fantasmas das notas (D-57): os títulos que ainda não são cards, aceitos com um clique ou recusados com o X, e a pausa depois de vários X. */
final class SuggestionController {

    private final MainView main;

    SuggestionController(MainView main) {
        this.main = main;
    }

    /** Up to four headings per note that are not cards yet and were not refused (D-57). */
    Map<String, List<String>> ghosts() {
        Map<String, List<String>> ghosts = new HashMap<>();
        if (GhostPause.hidden(System.currentTimeMillis())) {
            return ghosts;
        }
        for (Card card : main.editor.level()) {
            String text = main.notes.readNote(card);
            if (text == null) {
                continue;
            }
            java.util.Set<String> taken = new java.util.HashSet<>(card.refusedSections());
            card.innerCards().forEach(inner -> taken.add(inner.title()));
            // A suggestion taken is a card of the level linked to this one.
            main.editor.level().stream().filter(other -> card.links().contains(other.id()))
                    .forEach(other -> taken.add(other.title()));
            List<String> titles = io.github.luanfrombrazil.kvasir.note.NoteFormat.of(card.notePath()).headings(text).stream()
                    .filter(title -> !taken.contains(title))
                    .distinct()
                    .limit(main.MAX_GHOSTS)
                    .toList();
            if (!titles.isEmpty()) {
                ghosts.put(card.id(), titles);
            }
        }
        return ghosts;
    }

    /** What a refused ghost post-it is kept as, among the refused headings of the card. */
    private static String refusedNote(String id) {
        return "\\nota{" + id + "}";
    }

    /**
     * The notes of the reader that each card's note links to with \nota{…} and that no card of the
     * level is named after: a ghost post-it each, whether the note went to a trilha or not.
     */
    Map<String, List<io.github.luanfrombrazil.kvasir.graph.view.GraphView.NoteGhost>> noteGhosts() {
        Map<String, List<io.github.luanfrombrazil.kvasir.graph.view.GraphView.NoteGhost>> ghosts = new HashMap<>();
        if (GhostPause.hidden(System.currentTimeMillis())) {
            return ghosts;
        }
        java.util.Set<String> named = new java.util.HashSet<>();
        for (Card card : main.editor.level()) {
            String stem = io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(card.notePath());
            named.add(stem);
            named.add(stem.substring(stem.lastIndexOf('/') + 1));
        }
        Map<String, LibraryController.BookNote> notes = null;
        for (Card card : main.editor.level()) {
            String text = main.notes.readNote(card);
            if (text == null) {
                continue;
            }
            List<io.github.luanfrombrazil.kvasir.graph.view.GraphView.NoteGhost> found = new java.util.ArrayList<>();
            for (String name : io.github.luanfrombrazil.kvasir.note.NoteFormat.of(card.notePath()).links(text)) {
                if (named.contains(name) || card.refusedSections().contains(refusedNote(name))) {
                    continue;
                }
                if (notes == null) {
                    notes = new HashMap<>();
                    for (var note : main.library.bookNotes()) {
                        notes.put(note.id(), note);
                    }
                }
                LibraryController.BookNote note = notes.get(name);
                if (note != null && found.size() < main.MAX_GHOSTS) {
                    found.add(new io.github.luanfrombrazil.kvasir.graph.view.GraphView.NoteGhost(note.id(), note.note()));
                }
            }
            if (!found.isEmpty()) {
                ghosts.put(card.id(), found);
            }
        }
        return ghosts;
    }

    void noteGhostClicked(String cardId, String noteId, String title, double screenX, double screenY) {
        Card card = main.editor.level().stream().filter(c -> c.id().equals(cardId)).findFirst().orElse(null);
        LibraryController.BookNote note = main.library.bookNote(noteId).orElse(null);
        if (card == null || note == null) {
            return;
        }
        String shown = title.length() > 40 ? title.substring(0, 40) + "…" : title;
        javafx.scene.control.MenuItem create = new javafx.scene.control.MenuItem("Criar nota \u201c" + shown + "\u201d");
        create.setOnAction(e -> main.attempt(() -> {
            main.editor.createBookNote(note.id(), note.note(), note.quote(), note.work());
            main.afterEdit();
        }));
        javafx.scene.control.MenuItem refuse = new javafx.scene.control.MenuItem("Recusar sugestão");
        refuse.setOnAction(e -> noteGhostDismissed(cardId, noteId));
        new javafx.scene.control.ContextMenu(create, refuse).show(main.graphView, screenX, screenY);
    }

    void noteGhostDismissed(String cardId, String noteId) {
        Card card = main.editor.level().stream().filter(c -> c.id().equals(cardId)).findFirst().orElse(null);
        if (card != null) {
            main.attempt(() -> {
                main.editor.refuseSection(card, refusedNote(noteId));
                main.afterEdit();
            });
        }
    }

    void ghostClicked(String cardId, String title, double screenX, double screenY) {
        Card card = main.editor.level().stream().filter(c -> c.id().equals(cardId)).findFirst().orElse(null);
        if (card == null) {
            return;
        }
        javafx.scene.control.MenuItem create = new javafx.scene.control.MenuItem("Criar card \u201c" + title + "\u201d");
        create.setOnAction(e -> main.attempt(() -> {
            main.editor.createFromSuggestion(card, title);
            main.afterEdit();
        }));
        javafx.scene.control.MenuItem refuse = new javafx.scene.control.MenuItem("Recusar sugestão");
        refuse.setOnAction(e -> main.attempt(() -> {
            main.editor.refuseSection(card, title);
            main.afterEdit();
        }));
        new javafx.scene.control.ContextMenu(create, refuse).show(main.graphView, screenX, screenY);
    }

    void ghostDismissed(String cardId, String title) {
        Card card = main.editor.level().stream().filter(c -> c.id().equals(cardId)).findFirst().orElse(null);
        if (card != null) {
            main.attempt(() -> {
                main.editor.refuseSection(card, title);
                main.afterEdit();
            });
            if (GhostPause.dismissed(System.currentTimeMillis())) {
                showGhostOffer();
            }
        }
    }

    private javafx.scene.Node ghostOffer;
    private final javafx.animation.PauseTransition ghostOfferTime = new javafx.animation.PauseTransition(
            javafx.util.Duration.seconds(12));

    /** After a few X in a row: hide every suggestion for a while. */
    private void showGhostOffer() {
        hideGhostOffer();
        HBox toast = new HBox(8, new Label("Ocultar sugestões?"));
        record Choice(String name, java.time.Duration time) {
        }
        for (Choice choice : List.of(new Choice("1 dia", java.time.Duration.ofDays(1)),
                new Choice("1 semana", java.time.Duration.ofDays(7)), new Choice("Até reativar", null))) {
            Button button = new Button(choice.name());
            button.getStyleClass().add("deck-new");
            button.setOnAction(e -> {
                GhostPause.hide(System.currentTimeMillis(), choice.time());
                main.saveSettings();
                hideGhostOffer();
                main.graphView.setGhosts(ghosts());
                main.graphView.setNoteGhosts(noteGhosts());
            });
            toast.getChildren().add(button);
        }
        Button close = new Button();
        close.setGraphic(io.github.luanfrombrazil.kvasir.ui.Icons.icon("close", 12));
        close.getStyleClass().add("icon-button");
        close.setAccessibleText("Fechar");
        close.setOnAction(e -> hideGhostOffer());
        toast.getChildren().add(close);
        toast.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        toast.getStyleClass().add("deck-toast");
        toast.setMaxSize(javafx.scene.layout.Region.USE_PREF_SIZE, javafx.scene.layout.Region.USE_PREF_SIZE);
        StackPane.setAlignment(toast, javafx.geometry.Pos.BOTTOM_CENTER);
        StackPane.setMargin(toast, new Insets(0, 0, 24, 0));
        ghostOffer = toast;
        main.graphArea.getChildren().add(toast);
        ghostOfferTime.setOnFinished(e -> hideGhostOffer());
        ghostOfferTime.playFromStart();
    }

    private void hideGhostOffer() {
        ghostOfferTime.stop();
        if (ghostOffer != null) {
            main.graphArea.getChildren().remove(ghostOffer);
            ghostOffer = null;
        }
    }

    /** For tests. */
    boolean ghostOfferShown() {
        return ghostOffer != null;
    }
}
