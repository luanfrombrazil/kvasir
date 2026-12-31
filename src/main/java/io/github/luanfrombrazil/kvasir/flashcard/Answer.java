package io.github.luanfrombrazil.kvasir.flashcard;

/** The four answers of the session, keys 1 to 4. */
public enum Answer {
    AGAIN("De novo"), HARD("Difícil"), GOOD("Bom"), EASY("Fácil");

    private final String label;

    Answer(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 1 for De novo to 4 for Fácil, as the keys and as FSRS counts them. */
    public int grade() {
        return ordinal() + 1;
    }
}
