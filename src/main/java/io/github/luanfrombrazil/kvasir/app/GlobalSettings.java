package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.graph.view.WheelKeys;
import io.github.luanfrombrazil.kvasir.note.NoteDocument;
import io.github.luanfrombrazil.kvasir.note.NoteEditorPane;
import io.github.luanfrombrazil.kvasir.note.NoteFormat;
import io.github.luanfrombrazil.kvasir.note.TectonicCompiler;
import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import io.github.luanfrombrazil.kvasir.ui.Menus;

import java.util.Map;

/**
 * The settings that the modules keep for the whole app (keys, mouse wheel, suggestions, actions, the menus'
 * shortcuts, the notes' author, format and engine, the Vim mode): read from and written to the settings of the
 * vault in one place, each under its key.
 */
final class GlobalSettings {

    private static final String SHORTCUTS = "shortcuts";
    private static final String MENU_SHORTCUTS = "menuShortcuts";
    private static final String WHEEL_KEYS = "wheelKeys";
    private static final String GHOSTS_HIDDEN_UNTIL = "ghostsHiddenUntil";
    private static final String CARD_ACTIONS = "cardActions";
    private static final String NOTE_AUTHOR = "note-author";
    private static final String NOTE_FORMAT = "note-format";
    private static final String LATEX_ENGINE = "latex-engine";
    private static final String VIM = "vim";
    private static final String CALENDAR = "calendar";
    private static final String NOTICES = "notices";
    private static final String GIT = "git";

    private GlobalSettings() {
    }

    /** Gives each module what the saved settings have for it, or its default. */
    static void load(Map<String, Object> saved) {
        Shortcuts.load(saved.get(SHORTCUTS) instanceof Map<?, ?> keys ? keys : Map.of());
        WheelKeys.load(saved.get(WHEEL_KEYS));
        GhostPause.load(saved.get(GHOSTS_HIDDEN_UNTIL));
        CardActions.load(saved.get(CARD_ACTIONS));
        Menus.setShortcutsShown(!Boolean.FALSE.equals(saved.get(MENU_SHORTCUTS)));
        NoteDocument.setAuthor(saved.get(NOTE_AUTHOR) instanceof String author ? author : "");
        NoteFormat.setPreferred(NoteFormat.byId(saved.get(NOTE_FORMAT) instanceof String format ? format : "tex"));
        TectonicCompiler.setEngine(TectonicCompiler.Engine.of(saved.get(LATEX_ENGINE)));
        NoteEditorPane.setVimOn(Boolean.TRUE.equals(saved.get(VIM)));
        io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.set(
                io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.fromData(saved.get(CALENDAR)));
        io.github.luanfrombrazil.kvasir.desk.NoticeSettings.set(
                io.github.luanfrombrazil.kvasir.desk.NoticeSettings.fromData(saved.get(NOTICES)));
        io.github.luanfrombrazil.kvasir.versions.GitSettings.set(
                io.github.luanfrombrazil.kvasir.versions.GitSettings.fromData(saved.get(GIT)));
    }

    /** Puts what each module has now into the settings to be saved. */
    static void save(Map<String, Object> settings) {
        settings.put(SHORTCUTS, Shortcuts.toData());
        settings.put(WHEEL_KEYS, WheelKeys.toData());
        settings.put(GHOSTS_HIDDEN_UNTIL, GhostPause.toData());
        settings.put(CARD_ACTIONS, CardActions.toData());
        settings.put(MENU_SHORTCUTS, Menus.shortcutsShown());
        settings.put(NOTE_AUTHOR, NoteDocument.author());
        settings.put(NOTE_FORMAT, NoteFormat.preferred().id());
        settings.put(LATEX_ENGINE, TectonicCompiler.engine().name());
        settings.put(VIM, NoteEditorPane.vimOn());
        settings.put(CALENDAR, io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.current().toData());
        settings.put(NOTICES, io.github.luanfrombrazil.kvasir.desk.NoticeSettings.current().toData());
        settings.put(GIT, io.github.luanfrombrazil.kvasir.versions.GitSettings.current().toData());
    }
}
