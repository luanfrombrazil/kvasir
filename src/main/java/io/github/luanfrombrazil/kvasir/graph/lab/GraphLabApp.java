package io.github.luanfrombrazil.kvasir.graph.lab;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** The graph lab on its own, for future tests. Run with: mvn javafx:run -Plab */
public class GraphLabApp extends Application {

    @Override
    public void start(Stage window) {
        io.github.luanfrombrazil.kvasir.ui.Fonts.load();
        Scene scene = new Scene(new GraphLab(), 1500, 900);
        scene.getStylesheets().add(getClass()
                .getResource("/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
        window.setTitle("Kvasir · Laboratório do grafo");
        window.setScene(scene);
        window.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
