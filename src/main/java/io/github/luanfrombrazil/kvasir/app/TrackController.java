package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.track.Track;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;

import java.util.List;
import java.util.Map;

/** As trilhas: Nova trilha, Apagar trilha com o nome digitado, Exportar trilha e Importar trilha de um .zip ou de um repositório. */
final class TrackController {

    private final MainView main;

    TrackController(MainView main) {
        this.main = main;
    }

    /**
     * Apagar trilha, as deleting a repository on GitHub: the button frees itself only when the
     * track's name is typed.
     */
    private boolean confirmByName(Track track) {
        return trackNameDialog(track).showAndWait().isPresent();
    }

    /** The question of Apagar trilha: Apagar frees itself only when the track's name is typed. */
    io.github.luanfrombrazil.kvasir.ui.AppDialog trackNameDialog(Track track) {
        var dialog = new io.github.luanfrombrazil.kvasir.ui.AppDialog(main.window(), "Apagar a trilha “" + track.name() + "”?");
        TextField typed = new TextField();
        typed.setPromptText("Digite “" + track.name() + "”");
        dialog.content(typed);
        dialog.cancel();
        Button delete = dialog.button("delete", "Apagar", io.github.luanfrombrazil.kvasir.ui.AppDialog.Kind.DANGER);
        delete.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                () -> !typed.getText().strip().equals(track.name().strip()), typed.textProperty()));
        return dialog;
    }

    /** Clique direito › Apagar: the track's folder goes to the system trash, and its records go. */
    void deleteTrack(Track track) {
        if (!confirmByName(track)) {
            return;
        }
        removeTrack(track);
    }

    /** Takes the track out, with no question: the last one too, leaving the vault empty. */
    void removeTrack(Track track) {
        main.attempt(() -> {
            for (MainView.Doc doc : List.copyOf(main.docs)) {
                if (doc.note() && main.locate(doc.card().id()).map(found -> found.track() == track).orElse(false)) {
                    main.closeDoc(doc);
                }
            }
            boolean showing = main.editor != null && main.editor.track() == track;
            if (showing) {
                main.notes.closeNoteEditor();
                main.closeCardEditor();
            }
            main.editors.remove(track);
            main.kanbanChoices.remove(track.id());
            main.vault.deleteTrack(track);
            main.deckController.forgetTrack(track.id());
            if (showing) {
                main.editor = null;
                if (!main.vault.tracks().isEmpty()) {
                    main.openTrack(main.vault.tracks().getFirst());
                } else {
                    main.graphView.show(new io.github.luanfrombrazil.kvasir.graph.Graph(List.of(), List.of(), List.of()),
                            Map.of(), List.of());
                }
            }
            main.explorerPane.rebuildExplorer();
            // The open view stays, now with the empty state when no track is left.
            if (main.activeDoc == null && main.openView != null) {
                if (main.EXPLORER.equals(main.openView)) {
                    main.refreshExplorerView();
                }
                main.showCenter(main.viewArea());
            }
            main.saveSettings();
            main.status.setText("Trilha apagada. A pasta foi para a lixeira.");
        });
    }

    /** The name of a new track, typed in the explorer where the track will be; null when none is. */
    javafx.scene.control.TextField trackNameField;

    /** Nova trilha: a field at the end of the explorer, as "New folder" in VS Code. */
    void createTrack() {
        main.sidePanel.getChildren().setAll(main.explorerPane.expandedExplorer);
        main.explorerPane.setExplorerCollapsed(false);
        if (trackNameField != null) {
            trackNameField.requestFocus();
            return;
        }
        trackNameField = io.github.luanfrombrazil.kvasir.ui.InlineName.field("Nome da trilha",
                name -> main.attempt(() -> {
                    trackNameField = null;
                    Track track = main.vault.createTrack(name);
                    // A new track starts with the display chosen in the settings.
                    track.setDisplay(main.defaultDisplay);
                    main.vault.saveTrack(track);
                    main.explorerPane.rebuildExplorer();
                    main.openTrack(track);
                }),
                () -> {
                    if (trackNameField != null) {
                        trackNameField = null;
                        main.explorerPane.rebuildExplorer();
                    }
                });
        main.explorerPane.rebuildExplorer();
        main.explorer.scrollTo(main.explorer.getExpandedItemCount() - 1);
    }

    /** Exportar trilha: the .zip of its folder, which Importar trilha reads back. */
    void exportTrack(Track track) {
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.setInitialFileName(track.folder() + io.github.luanfrombrazil.kvasir.vault.TrackPackage.EXTENSION);
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Trilha", "*.zip"));
        java.io.File file = chooser.showSaveDialog(main.window());
        if (file != null) {
            main.attempt(() -> io.github.luanfrombrazil.kvasir.vault.TrackPackage.export(
                    main.vault.root().resolve(track.folder()), file.toPath()));
        }
    }

    /** Importar trilha: from a .zip made by Exportar trilha, or from a git repository. */
    void importTrack() {
        new ImportTrackDialog(main.window()).showAndWait().ifPresent(choice -> {
            if (choice.zip() != null) {
                importTrackFrom(() -> io.github.luanfrombrazil.kvasir.vault.TrackPackage.unzip(choice.zip(), temporaryFolder()));
            } else {
                main.status.setText("Clonando…");
                // A track cloned from a repository is another person's: Baixar brings the author's news (G-4).
                importTrackFrom(() -> {
                    java.nio.file.Path cloned = io.github.luanfrombrazil.kvasir.vault.TrackPackage.cloneRepository(choice.url(), temporaryFolder());
                    io.github.luanfrombrazil.kvasir.versions.VaultVersions.markFromAuthor(cloned);
                    return cloned;
                });
            }
        });
    }

    interface TrackSource {
        java.nio.file.Path folder() throws Exception;
    }

    private static java.nio.file.Path temporaryFolder() {
        return java.nio.file.Path.of(System.getProperty("java.io.tmpdir"));
    }

    /** Takes the folder out (a .zip, a clone) away from the screen, and brings the track in. */
    void importTrackFrom(TrackSource source) {
        Thread.ofVirtual().start(() -> {
            java.nio.file.Path folder;
            try {
                folder = source.folder();
            } catch (Exception e) {
                javafx.application.Platform.runLater(() -> main.fail("Erro: " + e.getMessage(), e));
                return;
            }
            javafx.application.Platform.runLater(() -> {
                // Only the folder the app made (trilha-… in the temporary folder) goes, never the temporary folder itself.
                java.nio.file.Path temporary = io.github.luanfrombrazil.kvasir.vault.TrackPackage.madeFolder(folder, temporaryFolder());
                main.attempt(() -> {
                    Track track = main.vault.importTrack(folder);
                    main.deckController.reload();
                    main.status.setText("");
                    main.explorerPane.rebuildExplorer();
                    main.openTrack(track);
                });
                if (temporary != null) {
                    io.github.luanfrombrazil.kvasir.vault.TrackPackage.deleteQuietly(temporary);
                }
            });
        });
    }
}
