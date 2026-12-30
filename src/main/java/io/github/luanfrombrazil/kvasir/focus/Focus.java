package io.github.luanfrombrazil.kvasir.focus;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.paint.Color;
import javafx.stage.Popup;
import javafx.stage.PopupWindow;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

/** The Foco module (D-88): the session, its menu and its questionnaire. The app only gives it a place. */
public final class Focus {

    /** What the module asks of the app. */
    public interface Host {

        /** The ring around the tomato, from 0 to 1; a negative number takes it away. */
        void ring(double progress, Color color);

        /** A block began: a focus block, or a break (also the end of the session). */
        void sound(boolean focus);

        /** A focus block stopped: the notices that waited can be shown. */
        void released();

        /** How many notices wait for the break. */
        int held();

        /** Shows a box over the whole window, which goes dark; null takes it away. */
        void dialog(Parent box);

        void failed(IOException error);
    }

    private final FocusStore store;
    private final Host host;
    private final FocusMenu menu;
    private final Popup popup = new Popup();
    private FocusSettings settings = FocusSettings.DEFAULT;
    private FocusSession session;

    public Focus(FocusStore store, Host host) {
        this.store = store;
        this.host = host;
        try {
            settings = store.settings();
        } catch (IOException e) {
            host.failed(e);
        }
        menu = new FocusMenu(new FocusMenu.Host() {
            @Override
            public void changed(FocusSettings value) {
                change(value);
            }

            @Override
            public void start() {
                session = new FocusSession(settings, LocalDateTime.now());
                refresh();
            }

            @Override
            public void pauseOrResume() {
                if (session.running()) {
                    session.pause();
                    host.released();
                } else {
                    session.resume(LocalDateTime.now());
                }
                refresh();
            }

            @Override
            public void end() {
                finish();
            }

        });
        menu.getStyleClass().add("root");
        popup.setAutoHide(true);
        popup.getContent().setAll(menu);
    }

    /** The choices kept for the next sessions. */
    public FocusSettings settings() {
        return settings;
    }

    /** Keeps other choices, as Configurações › Foco changes them. */
    public void update(FocusSettings value) {
        change(value);
    }

    /**
     * The questions to edit in place, for Configurações › Foco.
     *
     * @param done runs after Salvar or Cancelar, to build the page again
     */
    public javafx.scene.Node questionsEditor(Runnable done) {
        FocusQuestionnaire box = FocusQuestionnaire.edit(settings.questions(), questions -> {
            if (questions != null) {
                change(settings.withQuestions(questions));
            }
            done.run();
        });
        box.getStyleClass().remove("app-dialog");
        box.getChildren().removeFirst();
        box.setSpacing(10);
        return box;
    }

    private void change(FocusSettings value) {
        if (!value.equals(settings)) {
            settings = value;
            try {
                store.save(value);
            } catch (IOException e) {
                host.failed(e);
            }
        }
        refresh();
    }

    /** Opens the menu beside its button, growing up from it. */
    public void open(Node button, boolean barOnRight) {
        if (popup.isShowing()) {
            popup.hide();
            return;
        }
        refresh();
        menu.getStylesheets().setAll(button.getScene().getStylesheets());
        Bounds box = button.localToScreen(button.getBoundsInLocal());
        popup.setAnchorLocation(barOnRight ? PopupWindow.AnchorLocation.CONTENT_BOTTOM_RIGHT
                : PopupWindow.AnchorLocation.CONTENT_BOTTOM_LEFT);
        popup.show(button, barOnRight ? box.getMinX() - 8 : box.getMaxX() + 8, box.getCenterY() + 9);
        // No field starts selected.
        menu.requestFocus();
    }

    /** Once a second: lets the time of the session pass. */
    public void tick(LocalDateTime now) {
        if (session == null) {
            return;
        }
        boolean wasFocus = session.focusing();
        if (session.tick(now)) {
            if (settings.sound()) {
                host.sound(!session.over() && session.focusing());
            }
            if (session.over()) {
                finish();
                return;
            }
            if (wasFocus && !session.focusing()) {
                host.released();
            }
        }
        refresh();
    }

    /** While a focus block is going on, the notices wait. */
    public boolean silent() {
        return session != null && session.focusing();
    }

    private void finish() {
        FocusSession done = session;
        session = null;
        popup.hide();
        refresh();
        host.released();
        if (!done.worthKeeping()) {
            return;
        }
        save(done, List.of());
        if (settings.questionnaire() && !settings.questions().isEmpty()) {
            host.dialog(FocusQuestionnaire.ask(done.summary(), settings.questions(), answers -> {
                host.dialog(null);
                if (!answers.isEmpty()) {
                    save(done, answers);
                }
            }));
        }
    }

    /** The app is closing: the time done so far is kept. */
    public void close() {
        if (session != null && session.worthKeeping()) {
            save(session, List.of());
        }
        session = null;
    }

    private void save(FocusSession done, List<FocusStore.Answer> answers) {
        try {
            store.save(done, answers);
        } catch (IOException e) {
            host.failed(e);
        }
    }

    private void refresh() {
        menu.show(settings, session, host.held());
        if (session == null) {
            host.ring(-1, null);
        } else {
            host.ring(session.progress(), session.block().focus() ? FocusClock.FOCUS : FocusClock.BREAK);
        }
    }
}
