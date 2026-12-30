package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.note.NoteEditorPane;
import io.github.luanfrombrazil.kvasir.note.NoteLinks;
import io.github.luanfrombrazil.kvasir.track.Track;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** O editor de notas (D-84): a nota em sua aba, as citações, os links entre notas e o que muda no disco por fora. */
final class NoteController {

    private final MainView main;

    NoteController(MainView main) {
        this.main = main;
    }

    /** A note opens as a document, in a tab of its own (D-84). */
    void openNoteEditor(Card given) {
        Card card = main.current(given);
        String key = "note:" + card.id();
        if (main.docs.stream().noneMatch(d -> d.key().equals(key))) {
            // Next to the tab that is open, as in VS Code.
            int at = main.activeDoc == null ? main.docs.size() : main.docs.indexOf(main.activeDoc) + 1;
            main.docs.add(at, new MainView.Doc(key, card, null));
        }
        openNoteOf(card);
    }

    void openNoteOf(Card given) {
        // A tab may hold the card as it was before Baixar read the track again: the one the track has now.
        Card card = main.current(given);
        main.attempt(() -> {
            disposeNoteEditor();
            if (main.cardEditor == null || main.cardEditor.card() != card) {
                main.openCard(card.id());
            }
            main.vault.fillIfEmpty(main.editor.track(), card);
            main.noteEditor = new NoteEditorPane(() -> main.vault.notePath(card), main.vault.cacheFolder(card),
                    main.editor.track()::preamble, card::title, () -> linkTargets(card), this::closeNoteEditor);
            main.noteEditor.setCitations(() -> citations(card));
            Track writing = main.editor.track();
            main.noteEditor.setOnSaved(() -> {
                main.media.scheduleRelated();
                // Writing the note starts a card without tasks.
                main.cardUsed(writing, card);
            });
            main.noteEditor.setOnNoteLink(this::openNoteNamed);
            main.noteEditor.setOnOpenLink(main::openLink);
            Track track = main.editor.track();
            main.noteEditor.setOnCited(citation -> main.attempt(() -> main.bibliography.write(track, java.util.Set.of(citation.key()))));
            main.noteEditor.setBibliography((source, folder) -> main.attempt(() -> main.bibliography.prepare(track, source, folder)));
            // As in the screens: while writing, the graph gives way to the editor and the preview.
            // The note gives way first: the explorer and the card editor keep their width.
            main.noteEditor.setMinWidth(0);
            main.noteArea.setCenter(main.noteEditor);
            main.noteArea.setLeft(main.cardEditor);
            main.workspace.setRight(null);
            main.activeDoc = main.docs.stream().filter(d -> card.equals(d.card())).findFirst().orElse(null);
            main.showCenter(main.noteArea);
        });
    }

    String readNote(Card card) {
        try {
            return java.nio.file.Files.readString(main.vault.notePath(card));
        } catch (java.nio.file.NoSuchFileException e) {
            return null;
        } catch (IOException e) {
            return "";
        }
    }

    /**
     * What Inserir citação lists, by the key the Estante gives each work: the card's bibliography
     * first, then the rest of the Biblioteca.
     */
    List<io.github.luanfrombrazil.kvasir.note.NoteEditorPane.Citation> citations(Card card) {
        java.util.Set<String> ofCard = card.property(io.github.luanfrombrazil.kvasir.property.BibliographyProperty.class)
                .map(b -> b.works().stream().map(io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work::key)
                        .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new)))
                .orElse(new java.util.LinkedHashSet<>());
        List<io.github.luanfrombrazil.kvasir.note.NoteEditorPane.Citation> linked = new ArrayList<>();
        List<io.github.luanfrombrazil.kvasir.note.NoteEditorPane.Citation> others = new ArrayList<>();
        Map<String, io.github.luanfrombrazil.kvasir.note.NoteEditorPane.Citation> byKey = new HashMap<>();
        Map<String, io.github.luanfrombrazil.kvasir.bibliography.Reference> works = new java.util.LinkedHashMap<>();
        main.attempt(() -> works.putAll(main.bibliography.keys(main.editor.track())));
        works.forEach((key, work) -> {
            String detail = java.util.stream.Stream.of(work.author(), work.year()).filter(java.util.Objects::nonNull)
                    .collect(java.util.stream.Collectors.joining(", "));
            boolean mine = ofCard.contains(work.id());
            var citation = new io.github.luanfrombrazil.kvasir.note.NoteEditorPane.Citation(
                    key, work.title(), detail.isEmpty() ? null : detail, mine);
            if (mine) {
                byKey.put(work.id(), citation);
            } else {
                others.add(citation);
            }
        });
        // The card's works in the order of its bibliography.
        for (String key : ofCard) {
            if (byKey.containsKey(key)) {
                linked.add(byKey.get(key));
            }
        }
        linked.addAll(others);
        return linked;
    }

    /** The works of the Biblioteca, as a card's bibliography keeps them. */
    List<io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work> libraryWorks() {
        if (main.library.libraryFolder == null) {
            return List.of();
        }
        return main.bibliography.works().stream()
                .map(work -> new io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work(
                        work.id(), work.title(), work.author(), false))
                .sorted(java.util.Comparator.comparing(
                        io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work::title,
                        String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** A work of a card's bibliography, in the reader; one not read by the scan yet opens by its file. */
    void openWork(String key) {
        var online = main.bibliography.added(key);
        if (online != null) {
            if (online.url() != null) {
                main.openLink(online.url());
            }
        } else if (main.library.libraryItem(key).isPresent()) {
            main.library.openBook(key);
        } else if (workFound(key)) {
            main.library.openInReader(main.library.libraryFolder.resolve(key));
        }
    }

    /** Whether a work's file is still in the Biblioteca (D-85: a missing one is a ghost). */
    boolean workFound(String key) {
        return main.bibliography.added(key) != null || main.library.libraryFolder != null && Files.exists(main.library.libraryFolder.resolve(key));
    }

    /** The other cards of the open level, named by file name, or by path when the name repeats. */
    private List<NoteLinks.Target> linkTargets(Card current) {
        Map<String, Long> repeated = new HashMap<>();
        main.editor.level().forEach(c -> repeated.merge(fileName(c), 1L, Long::sum));
        List<NoteLinks.Target> targets = new java.util.ArrayList<>(main.editor.level().stream()
                .filter(c -> c != current)
                .map(c -> new NoteLinks.Target(
                        repeated.get(fileName(c)) > 1 ? io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(c.notePath()) : fileName(c),
                        c.title()))
                .toList());
        // Then the notes of the reader, whether they went to a trilha or not: one not yet a card here
        // shows beside this one as a ghost post-it.
        java.util.Set<String> named = new java.util.HashSet<>(repeated.keySet());
        for (var note : main.library.bookNotes()) {
            if (named.add(note.id())) {
                targets.add(new NoteLinks.Target(note.id(), bookNoteTitle(note.note())));
            }
        }
        return targets;
    }

    /** A note of the reader as the text of its \nota{…}: one line, short, with nothing LaTeX or a link would read. */
    static String bookNoteTitle(String note) {
        String line = note.strip().lines().findFirst().orElse("").replaceAll("[\\\\{}\\[\\]|%&#$_^~]", "").strip();
        return line.length() > 60 ? line.substring(0, 60).strip() + "…" : line;
    }

    /** A click on [[name]] on the paper of a .md: the note of that card opens, if it is on this level. */
    void openNoteNamed(String name) {
        if (main.editor == null) {
            return;
        }
        String wanted = name.strip();
        main.editor.level().stream()
                .filter(c -> io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(c.notePath()).equals(wanted)
                        || fileName(c).equals(wanted))
                .findFirst()
                .ifPresentOrElse(this::openNoteEditor, () -> main.status.setText("Nota não encontrada: " + wanted));
    }

    private static String fileName(Card card) {
        String path = io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(card.notePath());
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** Files changed outside the app, in a burst: redraw the graph and check the open note. */
    void applyExternalChanges() {
        boolean openNoteChanged = main.noteEditor != null
                && main.externalChanges.contains(main.noteEditor.texFile().toAbsolutePath());
        // The data of the tracks (.properties): only what another program changed counts, and its
        // track is read again; the app's own writes, seen here too, change nothing.
        java.util.Set<String> tracksChanged = new java.util.LinkedHashSet<>();
        boolean others = false;
        for (java.nio.file.Path path : main.externalChanges) {
            String track = main.trackOfProperties(path);
            if (track == null) {
                others |= !inProperties(path);
            } else if (path.getFileName().toString().endsWith(".yaml")
                    && io.github.luanfrombrazil.kvasir.vault.YamlFiles.changedOutside(path)) {
                tracksChanged.add(track);
            }
        }
        main.externalChanges.clear();
        for (String track : tracksChanged) {
            main.reloadTrackFromDisk(track);
        }
        if (others && main.editor != null && main.noteEditor == null) {
            main.showLevel(false);
        }
        if (openNoteChanged) {
            main.noteEditor.externalChange();
        }
    }

    private static boolean inProperties(java.nio.file.Path path) {
        for (java.nio.file.Path part : path) {
            if (part.toString().equals(io.github.luanfrombrazil.kvasir.vault.Vault.PROPERTIES)) {
                return true;
            }
        }
        return false;
    }

    /** The note is closed: its tab goes away and the module that was open, or the start page, comes back. */
    void closeNoteEditor() {
        if (main.noteEditor == null) {
            return;
        }
        Card card = main.cardEditor == null ? null : main.cardEditor.card();
        boolean wasShowing = main.activeDoc != null && main.activeDoc.note();
        leaveNote();
        main.docs.removeIf(d -> d.note() && (d.card() == card || d == main.activeDoc));
        main.activeDoc = null;
        if (!wasShowing) {
            main.showCenter(main.workspace.getCenter());
        } else if (main.openView == null) {
            main.openHome();
        } else {
            main.showCenter(main.viewArea());
        }
    }

    /** Another tab or a module takes the center: the note is saved and its editor let go; its tab stays. */
    void leaveNote() {
        if (main.noteEditor == null) {
            return;
        }
        disposeNoteEditor();
        main.showLevel(false);
        main.workspace.setRight(main.cardEditor);
    }

    private void disposeNoteEditor() {
        if (main.noteEditor != null) {
            main.noteEditor.saveNow();
            main.noteEditor = null;
            main.noteArea.setCenter(null);
            main.noteArea.setLeft(null);
        }
    }
}
