package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LevelEditorTest {

    @TempDir
    Path root;

    private Vault vault;
    private LevelEditor editor;

    @BeforeEach
    void setUp() throws IOException {
        vault = Vault.open(root);
        Track track = vault.createTrack("Trilha");
        editor = new LevelEditor(vault, track);
    }

    @AfterEach
    void tearDown() throws IOException {
        vault.close();
    }

    @Test
    void anArrowToAProposalAFileOrADeckIsAskedAboutWithoutError() throws IOException {
        // The right-click menu of an arrow asks these of both of its ends, which are not always cards of the level.
        Card card = editor.createCard("A", null);
        for (String end : List.of("draft:1", "file:livro.pdf", "deck:baralho")) {
            assertFalse(editor.linkedByHand(card.id(), end), end);
            assertFalse(editor.linked(card.id(), end), end);
            assertFalse(editor.canReverse(card.id(), end), end);
            assertFalse(editor.unlink(end, card.id()), end);
            assertFalse(editor.disconnect(card.id(), end), end);
        }
    }

    @Test
    void aCardMovesToAnotherTrackRelinkingTheChainAndUndoBringsItBack() throws IOException {
        Card first = editor.createCard("A", null);
        Card middle = editor.createCard("B", null);
        Card last = editor.createCard("C", null);
        editor.connect(first.id(), middle.id());
        editor.connect(middle.id(), last.id());
        Track other = vault.createTrack("Outra");
        Path oldNote = vault.notePath(middle);

        assertTrue(editor.moveToTrack(null, middle, other));

        assertTrue(other.cards().contains(middle));
        assertFalse(editor.track().cards().contains(middle));
        assertEquals(Set.of(first.id()), last.dependencies());
        assertTrue(middle.dependencies().isEmpty());
        assertTrue(Files.exists(vault.notePath(middle)));
        assertTrue(vault.notePath(middle).startsWith(root.resolve(other.folder())));
        assertTrue(other.option(state(middle)).isPresent());

        assertTrue(editor.undo());

        assertTrue(editor.track().cards().contains(middle));
        assertFalse(other.cards().contains(middle));
        assertEquals(Set.of(middle.id()), last.dependencies());
        assertEquals(Set.of(first.id()), middle.dependencies());
        assertEquals(oldNote, vault.notePath(middle));
        assertTrue(Files.exists(oldNote));
    }

    private static String state(Card card) {
        return card.property(StateProperty.class).orElseThrow().optionId();
    }

    private Set<String> dependenciesOnDisk(Card card) throws IOException {
        vault.close();
        vault = Vault.open(root);
        Card reloaded = vault.tracks().getFirst().cards().stream()
                .filter(c -> c.id().equals(card.id())).findFirst().orElseThrow();
        return reloaded.dependencies();
    }

    @Test
    void connectingBlocksTheDependentAndUndoBringsItBack() throws IOException {
        Card a = editor.createCard("A", new double[]{1, 2});
        Card b = editor.createCard("B", new double[]{3, 4});
        assertTrue(editor.connect(a.id(), b.id()));
        assertEquals("blocked", state(b));
        assertNull(a.fixedPoint());

        assertTrue(editor.undo());
        assertEquals("available", state(b));
        assertFalse(b.dependencies().contains(a.id()));
        assertEquals(1, a.fixedPoint()[0]);

        assertTrue(editor.redo());
        assertEquals("blocked", state(b));
        assertEquals(Set.of(a.id()), dependenciesOnDisk(b));
    }

    @Test
    void theSameLinkAgainUndoesItEitherWay() throws IOException {
        Card a = editor.createCard("A", null);
        Card b = editor.createCard("B", null);
        assertFalse(editor.linked(a.id(), b.id()));
        assertFalse(editor.disconnect(a.id(), b.id()));
        assertTrue(editor.connect(a.id(), b.id()));
        assertTrue(editor.linked(a.id(), b.id()));
        assertTrue(editor.linked(b.id(), a.id()));

        assertTrue(editor.disconnect(a.id(), b.id()));
        assertEquals("available", state(b));
        assertFalse(Files.readString(root.resolve(editor.track().folder()).resolve(".properties/cards/" + b.id() + ".yaml")).contains(a.id()));

        assertTrue(editor.connect(a.id(), b.id()));
        // From B to A: the link A -> B goes too, instead of being refused as a cycle.
        assertTrue(editor.disconnect(b.id(), a.id()));
        assertEquals("available", state(b));
        assertTrue(editor.undo());
        assertEquals("blocked", state(b));
        assertTrue(b.dependencies().contains(a.id()));
    }

    private Integer columnOnDisk(Card card) throws IOException {
        vault.close();
        vault = Vault.open(root);
        return vault.tracks().getFirst().cards().stream()
                .filter(c -> c.id().equals(card.id())).findFirst().orElseThrow().column();
    }

    @Test
    void aDraggedColumnIsSavedAndUndone() throws IOException {
        Card a = editor.createCard("A", null);
        Card b = editor.createCard("B", null);
        editor.connect(a.id(), b.id());
        editor.setColumn(b, 3);
        assertEquals(3, b.column());
        assertTrue(editor.undo());
        assertNull(b.column());
        assertTrue(editor.redo());
        assertEquals(3, columnOnDisk(b));
    }

    @Test
    void aLooseCardDraggedIntoAColumnLeavesItsPointAndUndoPutsItBack() throws IOException {
        Card loose = editor.createCard("Solto", new double[]{40, 70});
        editor.setColumn(loose, 2);
        assertEquals(2, loose.column());
        assertNull(loose.fixedPoint());

        assertTrue(editor.undo());
        assertNull(loose.column());
        assertEquals(40, loose.fixedPoint()[0]);
        assertEquals(70, loose.fixedPoint()[1]);

        assertTrue(editor.redo());
        assertEquals(2, columnOnDisk(loose));
        Card reloaded = vault.tracks().getFirst().cards().stream()
                .filter(c -> c.id().equals(loose.id())).findFirst().orElseThrow();
        assertNull(reloaded.fixedPoint());
    }

    @Test
    void aNewPrerequisiteGoesRightBeforeItsDependentWithItsChain() throws IOException {
        Card first = editor.createCard("A", null);
        Card second = editor.createCard("B", null);
        Card root = editor.createCard("C", null);
        Card next = editor.createCard("D", null);
        editor.connect(first.id(), second.id());
        editor.connect(root.id(), next.id());
        assertNull(second.column());

        // B sits in column 1 and C in column 0: B goes to column -1, and A to -2.
        assertTrue(editor.connect(second.id(), root.id()));
        assertEquals(-1, second.column());
        assertEquals(-2, first.column());
        assertNull(root.column());

        assertTrue(editor.undo());
        assertNull(second.column());
        assertNull(first.column());
        assertTrue(editor.redo());
        assertEquals(-2, columnOnDisk(first));
    }

    @Test
    void cycleIsRefusedAndLeavesNothingToUndo() throws IOException {
        Card a = editor.createCard("A", null);
        Card b = editor.createCard("B", null);
        editor.connect(a.id(), b.id());
        assertFalse(editor.connect(b.id(), a.id()));
        assertTrue(editor.undo());
        assertTrue(b.dependencies().isEmpty());
    }

    @Test
    void undoingCreationRemovesTheNoteAndTheCard() throws IOException {
        Card a = editor.createCard("A", null);
        Path note = root.resolve(a.notePath());
        assertTrue(Files.exists(note));
        editor.undo();
        assertFalse(Files.exists(note));
        assertTrue(editor.level().isEmpty());
        editor.redo();
        assertTrue(Files.exists(note));
        assertEquals(1, editor.level().size());
    }

    @Test
    void deletingACardFreesItsDependentsAndUndoRestoresEverything() throws IOException {
        Card a = editor.createCard("A", null);
        Card b = editor.createCard("B", null);
        editor.connect(a.id(), b.id());
        assertEquals("blocked", state(b));

        assertTrue(editor.deleteCard(a.id()));
        assertEquals("available", state(b));
        assertTrue(b.dependencies().isEmpty());

        editor.undo();
        assertEquals("blocked", state(b));
        assertEquals(Set.of(a.id()), b.dependencies());
        assertEquals(2, editor.level().size());
    }

    @Test
    void markingTasksMovesTheStateAndFreesDependents() throws IOException {
        Card a = editor.createCard("A", null);
        Card b = editor.createCard("B", null);
        editor.connect(a.id(), b.id());
        editor.add(a, PropertyKind.TASKS, p -> {
});
        editor.addTask(a, "Lista 1");
        editor.addTask(a, "Lista 2");
        editor.change(a, PropertyKind.TASKS, p -> p.setDone(0, true));
        assertEquals("in-progress", state(a));
        editor.change(a, PropertyKind.TASKS, p -> p.setDone(1, true));
        assertEquals("done", state(a));
        assertEquals("available", state(b));
        editor.undo();
        assertEquals("in-progress", state(a));
        assertEquals("blocked", state(b));
    }

    @Test
    void stateChosenByHandSticksAndCanBeUndone() throws IOException {
        Card a = editor.createCard("A", null);
        Card b = editor.createCard("B", null);
        editor.connect(a.id(), b.id());
        editor.setState(b, "in-progress");
        assertEquals("in-progress", state(b));
        editor.undo();
        assertEquals("blocked", state(b));
        editor.setState(b, null);
        assertTrue(b.property(StateProperty.class).isEmpty());
        editor.undo();
        assertEquals("blocked", state(b));
    }

    @Test
    void titleSelectionAndTextSurviveReopening() throws IOException {
        Card a = editor.createCard("A", null);
        var selection = editor.createSelection("Prioridade", java.util.List.of("Alta", "Baixa"));
        editor.setTitle(a, "Novo");
        editor.setSelection(a, selection.id(), selection.options().get(1).id());
        editor.addProperty(a, new io.github.luanfrombrazil.kvasir.property.TextProperty("Nome oficial", "Cálculo"));
        vault.close();
        vault = Vault.open(root);
        Track track = vault.tracks().getFirst();
        Card reloaded = track.cards().getFirst();
        assertEquals("Novo", reloaded.title());
        assertEquals("Baixa", track.selections().getFirst().options().get(1).name());
        assertEquals(selection.options().get(1).id(),
                reloaded.property(io.github.luanfrombrazil.kvasir.property.SelectionProperty.class).orElseThrow().optionId());
        assertEquals("Cálculo",
                reloaded.property(io.github.luanfrombrazil.kvasir.property.TextProperty.class).orElseThrow().value());
    }

    @Test
    void aGhostBecomesAnInnerCardAndARefusalIsRemembered() throws IOException {
        Card parent = editor.createCard("Cálculo II", null);
        Card inner = editor.createInnerCard(parent, "Derivadas parciais");
        assertEquals(java.util.List.of(inner), parent.innerCards());
        assertTrue(editor.level().contains(parent));
        editor.refuseSection(parent, "Exercícios");
        vault.close();
        vault = Vault.open(root);
        Card reloaded = vault.tracks().getFirst().cards().getFirst();
        assertEquals(Set.of("Exercícios"), reloaded.refusedSections());
        assertEquals("Derivadas parciais", reloaded.innerCards().getFirst().title());
    }

    @Test
    void aMovedFileGoesToTheLibraryAndUndoBringsItBack() throws IOException {
        Card card = editor.createCard("Cálculo II", null);
        Path pdf = Files.writeString(root.resolve("stewart.pdf"), "pdf");
        editor.addFiles(card, java.util.List.of(pdf), true);
        var element = vault.elements().get(card.links().iterator().next());
        assertTrue(element.moved());
        // Files never spread through the tracks: they go to the Biblioteca, ignored by git (D-96).
        assertTrue(Files.exists(root.resolve(".kvasir/library/stewart.pdf")));
        assertTrue(Files.readString(root.resolve(".kvasir/.gitignore")).contains("library/"));
        assertFalse(Files.exists(pdf));
        editor.undo();
        assertTrue(Files.exists(pdf));
        assertTrue(card.links().isEmpty());
        assertTrue(vault.elements().isEmpty());
    }

    @Test
    void aFileKeptByPathStaysWhereItIsAndSurvivesReopening() throws IOException {
        Card card = editor.createCard("Cálculo II", null);
        Path pdf = Files.writeString(root.resolve("livro.pdf"), "pdf");
        editor.addFiles(card, java.util.List.of(pdf), false);
        assertTrue(Files.exists(pdf));
        vault.close();
        vault = Vault.open(root);
        Card reloaded = vault.tracks().getFirst().cards().getFirst();
        var element = vault.elements().get(reloaded.links().iterator().next());
        assertEquals(pdf.toAbsolutePath(), vault.location(element));
    }

    @Test
    void aFileDroppedOnSpaceStaysThereCanBeLinkedAndForgotten() throws IOException {
        Card card = editor.createCard("Cálculo II", null);
        Path pdf = Files.writeString(root.resolve("prova.pdf"), "pdf");
        editor.placeFiles(java.util.List.of(pdf), false, 120, -40);
        var placed = vault.placedFiles(editor.track(), null);
        assertEquals(1, placed.size());
        assertEquals(120, placed.getFirst().point()[0]);

        editor.link(card, placed.getFirst().id());
        assertTrue(card.links().contains(placed.getFirst().id()));
        assertTrue(card.dependencies().isEmpty());

        vault.close();
        vault = Vault.open(root);
        editor = new LevelEditor(vault, vault.tracks().getFirst());
        Card reloaded = vault.tracks().getFirst().cards().getFirst();
        assertEquals(1, vault.placedFiles(editor.track(), null).size());

        editor.forgetFile(placed.getFirst().id());
        assertTrue(vault.placedFiles(editor.track(), null).isEmpty());
        assertTrue(reloaded.links().isEmpty());
        assertTrue(Files.exists(pdf));
        editor.undo();
        assertEquals(1, vault.placedFiles(editor.track(), null).size());
        assertEquals(1, reloaded.links().size());
    }

    @Test
    void renamingACardRenamesItsNoteFolderInnerNotesAndLinks() throws IOException {
        Card calculus = editor.createCard("asdasd", null);
        Card other = editor.createCard("Outra", null);
        Card inner = editor.createInnerCard(calculus, "Limites");
        Files.writeString(vault.notePath(other), "Ver \\nota{asdasd}{isso}.");
        Path oldNote = vault.notePath(calculus);

        editor.setTitle(calculus, "Cálculo II");

        assertEquals("trilha/calculo-ii.tex", calculus.notePath());
        assertFalse(Files.exists(oldNote));
        assertTrue(Files.exists(vault.notePath(calculus)));
        assertEquals("trilha/calculo-ii/limites.tex", inner.notePath());
        assertTrue(Files.exists(vault.notePath(inner)));
        assertEquals("Ver \\nota{calculo-ii}{isso}.", Files.readString(vault.notePath(other)));

        editor.undo();
        assertEquals("asdasd", calculus.title());
        assertEquals("trilha/asdasd.tex", calculus.notePath());
        assertEquals("trilha/asdasd/limites.tex", inner.notePath());
        assertTrue(Files.exists(vault.notePath(inner)));
        assertEquals("Ver \\nota{asdasd}{isso}.", Files.readString(vault.notePath(other)));
    }

    @Test
    void renamingACardRewritesTheLinksOfTheMarkdownNotes() throws IOException {
        Card calculus = editor.createCard("asdasd", null);
        Card summary = editor.createCard("Resumo", io.github.luanfrombrazil.kvasir.note.NoteFormat.MD,
                io.github.luanfrombrazil.kvasir.card.CardShape.NOTE);
        Files.writeString(vault.notePath(summary), "Ver [[asdasd]] e [[trilha/asdasd|isso]].");

        editor.setTitle(calculus, "Cálculo II");
        assertEquals("Ver [[calculo-ii]] e [[trilha/calculo-ii|isso]].", Files.readString(vault.notePath(summary)));

        editor.undo();
        assertEquals("Ver [[asdasd]] e [[trilha/asdasd|isso]].", Files.readString(vault.notePath(summary)));
    }

    @Test
    void aCardThatChangesLevelTakesTheLinksWrittenWithItsPath() throws IOException {
        Card calculus = editor.createCard("Cálculo", null);
        Card limits = editor.createCard("Limites", null);
        Card other = editor.createCard("Outra", null);
        editor.createInnerCard(calculus, "Derivadas");
        Files.writeString(vault.notePath(other), "Ver \\nota{trilha/limites}{isso} e \\nota{limites}{aquilo}.");

        assertTrue(editor.moveToLevel(limits, calculus));
        assertEquals("trilha/calculo/limites.tex", limits.notePath());
        assertEquals("Ver \\nota{trilha/calculo/limites}{isso} e \\nota{limites}{aquilo}.",
                Files.readString(vault.notePath(other)));

        editor.undo();
        assertEquals("trilha/limites.tex", limits.notePath());
        assertEquals("Ver \\nota{trilha/limites}{isso} e \\nota{limites}{aquilo}.", Files.readString(vault.notePath(other)));
    }

    @Test
    void aCardWhoseNameIsTakenWhereItGoesTakesTheLinksByNameOfItsOldLevel() throws IOException {
        Card calculus = editor.createCard("Cálculo", null);
        Card limits = editor.createCard("Limites", null);
        Card other = editor.createCard("Outra", null);
        Card inner = editor.createInnerCard(calculus, "Limites");
        Files.writeString(vault.notePath(other), "Ver \\nota{limites}{isso}.");
        Files.writeString(vault.notePath(inner), "Sobre \\nota{limites}{os de dentro}.");

        assertTrue(editor.moveToLevel(limits, calculus));
        assertEquals("trilha/calculo/limites-2.tex", limits.notePath());
        assertEquals("Ver \\nota{limites-2}{isso}.", Files.readString(vault.notePath(other)));
        assertEquals("Sobre \\nota{limites}{os de dentro}.", Files.readString(vault.notePath(inner)));

        editor.undo();
        assertEquals("trilha/limites.tex", limits.notePath());
        assertTrue(Files.exists(vault.notePath(limits)));
        assertEquals("Ver \\nota{limites}{isso}.", Files.readString(vault.notePath(other)));
        assertEquals("Sobre \\nota{limites}{os de dentro}.", Files.readString(vault.notePath(inner)));
    }

    @Test
    void cardsGroupedInANewModuleTakeTheLinksWrittenWithTheirPaths() throws IOException {
        Card limits = editor.createCard("Limites", null);
        Card other = editor.createCard("Outra", null);
        Files.writeString(vault.notePath(other), "Ver \\nota{trilha/limites}{isso}.");

        Card module = editor.groupIntoModule(java.util.List.of(limits));
        String moved = io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(limits.notePath());
        assertEquals(io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(module.notePath()) + "/limites", moved);
        assertEquals("Ver \\nota{" + moved + "}{isso}.", Files.readString(vault.notePath(other)));

        editor.undo();
        assertEquals("Ver \\nota{trilha/limites}{isso}.", Files.readString(vault.notePath(other)));
    }

    @Test
    void aNewEditClearsWhatCouldBeRedone() throws IOException {
        editor.createCard("A", null);
        editor.undo();
        editor.createCard("B", null);
        assertFalse(editor.redo());
    }

    @Test
    void innerCardsAreEditedInsideTheirParent() throws IOException {
        Card parent = editor.createCard("Pai", null);
        editor.open(parent);
        Card inner = editor.createCard("Filho", null);
        assertEquals(1, parent.innerCards().size());
        assertTrue(inner.notePath().contains("/pai/"));
    }

    @Test
    void theTypeIsEachCardsOwn() throws IOException {
        Card a = editor.createCard("A", null);
        Card b = editor.createCard("B", null);
        editor.setShape(a, io.github.luanfrombrazil.kvasir.card.CardShape.TASK);
        editor.setShape(b, io.github.luanfrombrazil.kvasir.card.CardShape.TASK);
        editor.setShape(a, io.github.luanfrombrazil.kvasir.card.CardShape.NOTE);
        assertEquals(io.github.luanfrombrazil.kvasir.card.CardShape.NOTE, a.shape());
        assertEquals(io.github.luanfrombrazil.kvasir.card.CardShape.TASK, b.shape());
        editor.undo();
        assertEquals(io.github.luanfrombrazil.kvasir.card.CardShape.TASK, a.shape());
        vault.close();
        vault = Vault.open(root);
        Card reloaded = vault.tracks().getFirst().cards().stream()
                .filter(c -> c.id().equals(b.id())).findFirst().orElseThrow();
        assertEquals(io.github.luanfrombrazil.kvasir.card.CardShape.TASK, reloaded.shape());
    }

    @Test
    void aCardBornFromNovoTakesItsType() throws IOException {
        Card card = editor.createCard("Lista", new double[]{1, 2}, LevelEditor.NEW_SHAPE + "task");
        assertEquals(io.github.luanfrombrazil.kvasir.card.CardShape.TASK, card.shape());
        editor.undo();
        assertTrue(editor.track().cards().isEmpty());
    }

    @Test
    void aCardFromBeforeTheShapeTakesItsTypesShapeOnceAndTheTypesGo() throws IOException {
        Card typed = editor.createCard("Cálculo", null);
        editor.createCard("Solto", null);
        vault.close();
        // As written before D-105 and D-117: the track has its types, and the card only its type.
        java.nio.file.Path data = root.resolve(editor.track().folder()).resolve(".properties");
        java.nio.file.Path trackFile = data.resolve("track.yaml");
        java.nio.file.Files.writeString(trackFile, java.nio.file.Files.readString(trackFile)
                + "types:\n- id: course\n  name: Disciplina\n  icon: ''\n  shape: container\n");
        try (var files = java.nio.file.Files.list(data.resolve("cards"))) {
            for (java.nio.file.Path file : files.toList()) {
                String text = java.nio.file.Files.readString(file).replaceAll("(?m)^shape:.*\\n", "");
                if (file.getFileName().toString().startsWith(typed.id())) {
                    text += "type: course\n";
                }
                java.nio.file.Files.writeString(file, text);
            }
        }
        vault = Vault.open(root);
        Track track = vault.tracks().getFirst();
        assertEquals(io.github.luanfrombrazil.kvasir.card.CardShape.CONTAINER, byTitle(track, "Cálculo").shape());
        assertEquals(io.github.luanfrombrazil.kvasir.card.CardShape.TOPIC, byTitle(track, "Solto").shape());
        vault.saveTrack(track);
        assertFalse(java.nio.file.Files.readString(trackFile).contains("types"));
        try (var files = java.nio.file.Files.list(data.resolve("cards"))) {
            for (java.nio.file.Path file : files.toList()) {
                assertFalse(java.nio.file.Files.readString(file).contains("type: course"), file.toString());
            }
        }
    }

    @Test
    void aSuggestionTakenIsACardBesideLinkedBothWaysWithNoDependency() throws IOException {
        Card module = editor.createCard("Matemática Discreta", null);
        Card created = editor.createFromSuggestion(module, "Bibliografia");
        assertEquals(java.util.List.of(module, created), editor.track().cards());
        assertTrue(module.innerCards().isEmpty());
        assertTrue(module.links().contains(created.id()));
        assertTrue(created.links().contains(module.id()));
        assertTrue(module.dependencies().isEmpty());
        assertTrue(created.dependencies().isEmpty());
        editor.undo();
        assertEquals(java.util.List.of(module), editor.track().cards());
        assertFalse(module.links().contains(created.id()));
        editor.redo();
        vault.close();
        vault = Vault.open(root);
        Track track = vault.tracks().getFirst();
        assertTrue(byTitle(track, "Matemática Discreta").links().contains(byTitle(track, "Bibliografia").id()));
        assertTrue(byTitle(track, "Bibliografia").links().contains(byTitle(track, "Matemática Discreta").id()));
    }

    @Test
    void theDayItWasDoneIsKeptWhileItStaysDone() throws IOException {
        Card card = editor.createCard("Lista 1", null);
        editor.setDone(card, true);
        assertEquals(java.time.LocalDate.now(), card.property(StateProperty.class).orElseThrow().doneOn());
        editor.setTitle(card, "Lista 1 entregue");
        assertEquals(java.time.LocalDate.now(), card.property(StateProperty.class).orElseThrow().doneOn());
        vault.close();
        vault = Vault.open(root);
        Track track = vault.tracks().getFirst();
        Card reloaded = byTitle(track, "Lista 1 entregue");
        assertEquals(java.time.LocalDate.now(), reloaded.property(StateProperty.class).orElseThrow().doneOn());
        LevelEditor again = new LevelEditor(vault, track);
        again.setDone(reloaded, false);
        assertNull(reloaded.property(StateProperty.class).orElseThrow().doneOn());
        again.undo();
        assertEquals(java.time.LocalDate.now(), reloaded.property(StateProperty.class).orElseThrow().doneOn());
    }

    private static Card byTitle(Track track, String title) {
        return track.cards().stream().filter(c -> c.title().equals(title)).findFirst().orElseThrow();
    }

    @Test
    void aCardGoesWithItsWholeInnerGraphAndComesBackInOrder() throws IOException {
        Card module = editor.createCard("Cálculo", null);
        Card first = editor.createInnerCard(module, "Limites");
        Card second = editor.createInnerCard(module, "Derivadas");
        editor.createInnerCard(first, "Epsilon");
        assertTrue(editor.deleteCard(module.id()));
        assertTrue(editor.track().cards().isEmpty());
        editor.undo();
        assertEquals(java.util.List.of(module), editor.track().cards());
        assertEquals(java.util.List.of(first, second), module.innerCards());
        assertEquals("Epsilon", first.innerCards().getFirst().title());
        vault.close();
        vault = Vault.open(root);
        Card reloaded = vault.tracks().getFirst().cards().getFirst();
        assertEquals(2, reloaded.innerCards().size());
    }

    @Test
    void graphSettingsShowLevelsFromZeroToAHundred() {
        assertEquals(0, GraphSettingsWindow.level(0.5, 8, 0.5));
        assertEquals(100, GraphSettingsWindow.level(0.5, 8, 8));
        assertEquals(50, GraphSettingsWindow.level(0.05, 1.5, GraphSettingsWindow.value(0.05, 1.5, 50)));
        assertEquals(1, ViewsController.eyeOpacity(10));
        assertEquals(0, ViewsController.eyeOpacity(ViewsController.EYE_REACH + 1));
        assertTrue(ViewsController.eyeOpacity(150) > ViewsController.eyeOpacity(250));
    }

    @Test
    void aTitleNamedAsAFolderBesideTheNoteGivesTheNoteAnotherName() throws IOException {
        Card card = editor.createCard("Limites", null);
        Path note = vault.root().resolve(card.notePath());
        // A folder of the same name beside it would become the note's inner graph.
        Files.createDirectories(note.resolveSibling("derivadas"));
        editor.setTitle(card, "Derivadas");
        assertEquals("Derivadas", card.title());
        assertFalse(Vault.baseName(card).equals("derivadas"), "the note took the name of the folder beside it");
        assertTrue(Files.exists(vault.root().resolve(card.notePath())), "the note is not where the card says");
    }
}
