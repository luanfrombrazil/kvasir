package io.github.luanfrombrazil.kvasir.desk;

/** What the app does outside its own window. Tests keep {@link #NONE}, which touches nothing. */
public interface Desk {

    Desk NONE = new Desk() {
        @Override
        public void notice(String title, String text, Runnable open) {
        }

        @Override
        public void sound() {
        }
    };

    /** A notification of the system; a click on it runs the action on the JavaFX thread. */
    void notice(String title, String text, Runnable open);

    void sound();
}
