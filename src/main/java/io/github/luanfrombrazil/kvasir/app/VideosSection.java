package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

/** A seção Vídeos do editor do card: cada vídeo com a marca de assistido, a miniatura, o título, o canal e o dia, e o campo que recebe um link colado. */
final class VideosSection implements PropertySection {

    private final CardEditorPane pane;

    VideosSection(CardEditorPane pane) {
        this.pane = pane;
    }

    /**
     * The videos: each with its thumbnail, title, channel and date, a click opening it in the
     * browser; a YouTube link pasted in the field adds one, and the card gains Vídeos with it.
     */
    @Override
    public String key() {
        return "videos";
    }

    @Override
    public PropertyKind<?> kind() {
        return PropertyKind.VIDEOS;
    }

    @Override
    public Node draw() {
        List<io.github.luanfrombrazil.kvasir.property.VideosProperty.Video> videos = pane.card
                .property(io.github.luanfrombrazil.kvasir.property.VideosProperty.class)
                .map(io.github.luanfrombrazil.kvasir.property.VideosProperty::videos).orElse(List.of());
        VBox section = pane.section("Vídeos", videos.isEmpty() ? "" : String.valueOf(videos.size()));
        for (int i = 0; i < videos.size(); i++) {
            int index = i;
            var video = videos.get(i);
            Node picture = thumbnail(video);
            Label title = new Label(video.known() ? video.title() : video.url());
            title.getStyleClass().add("video-title");
            title.setWrapText(true);
            title.setMaxHeight(36);
            List<String> about = new ArrayList<>();
            if (video.channel() != null) {
                about.add(video.channel());
            }
            if (video.published() != null) {
                try {
                    about.add(java.time.LocalDate.parse(video.published()).format(pane.DAY));
                } catch (java.time.format.DateTimeParseException ignored) {
                    about.add(video.published());
                }
            }
            Label detail = new Label(String.join(" · ", about));
            detail.getStyleClass().add("row-detail");
            detail.setWrapText(true);
            detail.setWrapText(true);
            VBox text = new VBox(2, title, detail);
            text.setMinWidth(0);
            HBox.setHgrow(text, Priority.ALWAYS);
            javafx.scene.control.CheckBox watched = new javafx.scene.control.CheckBox();
            watched.setSelected(video.watched());
            watched.setAccessibleText("Assistido");
            watched.setTooltip(new Tooltip("Assistido"));
            watched.setOnAction(e -> pane.apply(() -> pane.editor.watchVideo(pane.card, index, watched.isSelected(),
                    pane.host.bookRead())));
            watched.setOnMouseClicked(javafx.scene.input.MouseEvent::consume);
            HBox row = new HBox(10, watched, picture, text, pane.removeButton(() -> pane.apply(() -> pane.editor.change(pane.card, PropertyKind.VIDEOS, p -> p.videos().remove((int) index)))));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().addAll("editor-row", "video-row");
            row.setOnMouseClicked(e -> {
                if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                    pane.host.cardUsed(pane.card);
                    pane.host.openLink(video.url());
                }
            });
            Tooltip.install(row, new Tooltip(video.url()));
            section.getChildren().add(row);
        }
        section.getChildren().add(pane.withId("videos-field", pane.addField("Colar link do YouTube", text -> {
            if (io.github.luanfrombrazil.kvasir.video.YouTube.isVideo(text)) {
                pane.apply(() -> pane.editor.add(pane.card, PropertyKind.VIDEOS, p -> p.add(text)));
                pane.host.fetchVideos(pane.card);
            }
        })));
        return section;
    }

    /** The 16:9 thumbnail from the cache, or a dark frame with the play mark until it comes. */
    private Node thumbnail(io.github.luanfrombrazil.kvasir.property.VideosProperty.Video video) {
        java.nio.file.Path file = video.thumbnail() == null ? null : pane.host.videoThumbnail(video.thumbnail());
        StackPane frame = new StackPane();
        frame.getStyleClass().add("video-thumb");
        frame.setMinSize(64, 36);
        frame.setPrefSize(64, 36);
        frame.setMaxSize(64, 36);
        if (file != null && java.nio.file.Files.exists(file)) {
            javafx.scene.image.ImageView image = new javafx.scene.image.ImageView(
                    new javafx.scene.image.Image(file.toUri().toString(), 128, 72, true, true, true));
            image.setFitWidth(64);
            image.setFitHeight(36);
            image.setPreserveRatio(false);
            javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle(64, 36);
            clip.setArcWidth(8);
            clip.setArcHeight(8);
            image.setClip(clip);
            frame.getChildren().add(image);
        } else {
            frame.getChildren().add(Icons.icon("play", 14, Palette.PLAY));
        }
        return frame;
    }
}
