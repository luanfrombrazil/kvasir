package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.flashcard.Answer;
import io.github.luanfrombrazil.kvasir.flashcard.Cloze;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** What the review shows (R1, R2) for one question of a flashcard, by its type. */
public final class StudyPrompts {

    private StudyPrompts() {
    }

    /**
     * @param deck     the deck, the title of the review
     * @param flashcard the flashcard asked
     * @param key      which of its questions
     * @param progress "5 de 23 hoje"
     * @param waits    the interval of each answer
     * @param url      the URL of a picture, from its path in the vault; null when it is gone
     */
    public static StudyView.Prompt prompt(String deck, Flashcard flashcard, String key, String progress,
                                          Map<Answer, String> waits, Function<String, String> url) {
        String detail = flashcard.type().label();
        List<String> frontImages = urls(flashcard.frontImages(), url);
        List<String> backImages = urls(flashcard.backImages(), url);
        String front = flashcard.front();
        String back = flashcard.back();
        return switch (flashcard.type()) {
            case BASIC -> "back".equals(key)
                    ? new StudyView.Prompt(deck, detail + " · invertido", progress, plain(back), plain(front), null,
                    null, waits, List.of(), -1, backImages, frontImages)
                    : new StudyView.Prompt(deck, detail, progress, plain(front), plain(back), null, null, waits,
                    List.of(), -1, frontImages, backImages);
            case TYPE_ANSWER -> new StudyView.Prompt(deck, detail, progress, plain(front), List.of(), null,
                    back == null || back.isBlank() ? null : back, waits, List.of(), -1, frontImages, backImages);
            case CHOICE -> {
                List<String> choices = new ArrayList<>();
                int correct = -1;
                for (Flashcard.Choice choice : flashcard.choices()) {
                    if (choice.correct() && correct < 0) {
                        correct = choices.size();
                    }
                    choices.add(choice.text());
                }
                yield new StudyView.Prompt(deck, detail, progress, plain(front), plain(back), null, null, waits,
                        choices, correct, frontImages, backImages);
            }
            case CLOZE -> {
                List<String> gaps = Cloze.keys(front);
                int n = Math.max(1, gaps.indexOf(key) + 1);
                int count = gaps.size();
                List<StudyView.Piece> answer = new ArrayList<>(pieces(Cloze.answer(front, n)));
                if (back != null && !back.isBlank()) {
                    // The Verso comes after the filled text, as what the answer adds.
                    answer.add(new StudyView.Piece("\n\n" + back.strip(), false));
                }
                yield new StudyView.Prompt(deck, count > 1 ? detail + " " + n + " de " + count : detail, progress,
                        pieces(Cloze.question(front, n)), answer, null, null, waits,
                        List.of(), -1, frontImages, backImages);
            }
            case OCCLUSION -> {
                int asked = Math.max(0, flashcard.regions().stream().map(Flashcard.Region::key).toList().indexOf(key));
                List<StudyView.Area> areas = flashcard.regions().stream()
                        .map(r -> new StudyView.Area(r.x(), r.y(), r.width(), r.height(), r.cover().key()))
                        .toList();
                String picture = flashcard.image() == null ? null : url.apply(flashcard.image());
                int count = areas.size();
                yield new StudyView.Prompt(deck, count > 1 ? detail + " " + (asked + 1) + " de " + count : detail,
                        progress, plain(front), plain(back),
                        picture == null ? null : new StudyView.Picture(picture, areas, asked), null, waits,
                        List.of(), -1, frontImages, backImages);
            }
        };
    }

    private static List<StudyView.Piece> plain(String text) {
        return text == null || text.isBlank() ? List.of() : List.of(new StudyView.Piece(text.strip(), false));
    }

    private static List<StudyView.Piece> pieces(List<Cloze.Piece> pieces) {
        return pieces.stream().map(p -> new StudyView.Piece(p.text(), p.marked())).toList();
    }

    private static List<String> urls(List<String> paths, Function<String, String> url) {
        return paths.stream().map(url).filter(u -> u != null).toList();
    }
}
