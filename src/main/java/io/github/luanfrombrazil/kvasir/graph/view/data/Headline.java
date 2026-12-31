package io.github.luanfrombrazil.kvasir.graph.view.data;

/**
 * The one line a card without tasks shows under its title: the most relevant of its date, its
 * video and its bibliography (see docs/modelagem.md).
 *
 * @param icon   "calendar", "play" or "book"
 * @param text   such as "Prova · 12/12", the video's title or "Stewart, 2016"
 * @param detail drawn fainter after the text, such as "em 3 dias", the channel or "+2"; or null
 * @param alert  drawn in the color of a late card: a date that has passed without the card being done
 */
public record Headline(String icon, String text, String detail, boolean alert) {
}
