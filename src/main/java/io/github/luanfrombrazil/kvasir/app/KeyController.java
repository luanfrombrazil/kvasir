package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import java.util.List;

/** As teclas do app: os atalhos que valem em qualquer lugar, os dos menus sobre os cards selecionados e o Esc, Delete e Ctrl Z. */
final class KeyController {

    private final MainView main;

    KeyController(MainView main) {
        this.main = main;
    }

    void onKey(KeyEvent event) {
        if (Shortcuts.matches(Shortcuts.FIND, event)) {
            // Ctrl F: in the note, find in its text; anywhere else, search the cards in the explorer.
            if (main.noteEditor != null && main.workspace.getCenter() == main.noteArea) {
                main.noteEditor.showFind();
            } else {
                main.explorerPane.focusExplorerSearch();
            }
            event.consume();
            return;
        }
        if (main.DECK.equals(main.openView) && main.activeDoc == null
                && !(event.getTarget() instanceof javafx.scene.control.TextInputControl) && main.deckController.key(event)) {
            event.consume();
            return;
        }
        if (main.moduleBar.handleKey(event) || appShortcut(event)) {
            return;
        }
        if (event.getCode() == KeyCode.ESCAPE && main.composer.active()) {
            main.composer.stop();
            event.consume();
            return;
        }
        // Keys typed in a text, the note in LaTeX included, belong to the text: Delete erases a letter there,
        // never the card, and Ctrl Z undoes the typing, not the graph.
        if (event.getTarget() instanceof javafx.scene.control.TextInputControl
                || event.getTarget() instanceof org.fxmisc.richtext.GenericStyledArea<?, ?, ?>
                || main.editor == null) {
            return;
        }
        if (Shortcuts.matches(Shortcuts.UNDO, event)) {
            main.attempt(() -> {
                if (main.editor.undo()) {
                    main.afterEdit();
                }
            });
            event.consume();
        } else if (Shortcuts.matches(Shortcuts.REDO, event)) {
            main.attempt(() -> {
                if (main.editor.redo()) {
                    main.afterEdit();
                }
            });
            event.consume();
        } else if (Shortcuts.matches(Shortcuts.DELETE, event) && !main.selectedCards().isEmpty()) {
            main.deleteSelected(main.selectedCards());
            event.consume();
        } else if (cardKey(event)) {
            event.consume();
        }
    }

    /** The keys of the menus' items (menus de contexto): they act on the selected cards of the view. */
    private boolean cardKey(KeyEvent event) {
        boolean inGraph = main.activeDoc == null && "graph".equals(main.openView);
        List<String> chosen = main.selectedCards();
        String one = chosen.isEmpty() ? null : chosen.getFirst();
        Card card = one == null ? null : main.cardIn(one);
        if (inGraph && (Shortcuts.matches(Shortcuts.CONTEXT_MENU, event) || event.getCode() == KeyCode.CONTEXT_MENU)) {
            return main.graphView.showSelectedMenu();
        } else if (inGraph && Shortcuts.matches(Shortcuts.SELECT_ALL, event)) {
            main.graphView.selectAll();
        } else if (inGraph && Shortcuts.matches(Shortcuts.FIT, event)) {
            main.graphView.fit();
        } else if (inGraph && Shortcuts.matches(Shortcuts.LEVEL_UP, event)) {
            main.levelUp();
        } else if (inGraph && Shortcuts.matches(Shortcuts.PASTE, event) && main.contextMenus.hasCut()) {
            main.contextMenus.paste();
        } else if (card == null) {
            return false;
        } else if (Shortcuts.matches(Shortcuts.OPEN_NOTE, event)) {
            main.home.openCardNote(one);
        } else if (Shortcuts.matches(Shortcuts.RENAME, event)) {
            if ("kanban".equals(main.openView)) {
                main.showNewCard(card, MainView.NewCardPlace.KANBAN);
            } else if (inGraph) {
                main.graphView.rename(one);
            } else {
                main.openCard(one);
            }
        } else if (Shortcuts.matches(Shortcuts.DUPLICATE, event)) {
            main.contextMenus.duplicate(chosen);
        } else if (inGraph && Shortcuts.matches(Shortcuts.CUT, event)) {
            main.contextMenus.cut(chosen);
        } else if (Shortcuts.matches(Shortcuts.SHOW_IN_FOLDER, event)) {
            main.showInFolder(main.vault.notePath(card));
        } else if (Shortcuts.matches(Shortcuts.COPY_PATH, event)) {
            main.copyText(main.vault.notePath(card).toString());
        } else {
            return false;
        }
        return true;
    }

    /** The keys of the start page's shortcuts, which work anywhere in the app. */
    private boolean appShortcut(KeyEvent event) {
        Runnable action = null;
        if (Shortcuts.matches(Shortcuts.NEW_TRACK, event)) {
            action = main.tracks::createTrack;
        } else if (Shortcuts.matches(Shortcuts.NEW_NOTE, event)) {
            action = main.home::newNote;
        } else if (Shortcuts.matches(Shortcuts.GO_TO_FILE, event)) {
            action = main.home::goToFileSearch;
        } else if (Shortcuts.matches(Shortcuts.COMMANDS, event)) {
            action = () -> main.home.showCommands(main.workspace);
        } else if (Shortcuts.matches(Shortcuts.CLOSE_TAB, event) && main.activeDoc != null) {
            MainView.Doc open = main.activeDoc;
            action = () -> main.closeDoc(open);
        } else if (Shortcuts.matches(Shortcuts.REOPEN_TAB, event) && !main.closedDocs.isEmpty()) {
            action = main::reopenDoc;
        }
        if (action == null) {
            return false;
        }
        event.consume();
        action.run();
        return true;
    }
}
