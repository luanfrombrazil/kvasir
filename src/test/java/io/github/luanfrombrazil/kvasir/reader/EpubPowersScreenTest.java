package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.ui.Hands;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/**
 * On screen: a table of an EPUB with powers and the calls of notes (m², H₂O, Área¹) is shown as
 * a table, not as loose paragraphs. Only runs with:
 * mvn test -Dcapture=true -Dtest=EpubPowersScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class EpubPowersScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path temp;

    private ReaderView reader;

    @Test
    void aTableWithPowersIsATable() throws Exception {
        StringBuilder body = new StringBuilder("<h1>Unidades</h1><p>As grandezas mais usadas no capítulo:</p>"
                + "<table><tr><th>Grandeza</th><th>Unidade</th></tr>"
                + "<tr><td>Área<sup>1</sup></td><td>m<sup>2</sup></td></tr>"
                + "<tr><td>Volume</td><td>m<sup>3</sup></td></tr>"
                + "<tr><td>Água</td><td>H<sub>2</sub>O</td></tr></table>"
                + "<p><sup>1</sup> Medida em metros quadrados.</p>");
        for (int i = 1; i <= 6; i++) {
            body.append("<p>Parágrafo ").append(i).append(". Uma área de 3 m<sup>2</sup> cabe numa mesa grande.</p>");
        }
        Path book = TestBooks.chapters(temp.resolve("unidades.epub"), body.toString());
        Hands.play(() -> reader = ReaderView.open(book, "Unidades", ReaderSettings.DEFAULT, 0, 0, new ReaderView.Host() {
            @Override
            public void back() {
            }

            @Override
            public void moved(int chapter, double fraction, int page, int pages, double progress) {
            }

            @Override
            public void settingsChanged(ReaderSettings before, ReaderSettings settings) {
            }
        }), 1300, 800, CSS, hands -> {
            hands.pause(40);
            hands.capture("epub-tabela-com-expoentes.png");
        });
    }
}
