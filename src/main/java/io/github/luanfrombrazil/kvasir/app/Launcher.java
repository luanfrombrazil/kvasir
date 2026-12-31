package io.github.luanfrombrazil.kvasir.app;

import javafx.application.Application;

/**
 * The entry point of the installed program. JavaFX refuses to start from the class path when the
 * main class is an Application itself, so the installer starts here.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        Application.launch(KvasirApp.class, args);
    }
}
