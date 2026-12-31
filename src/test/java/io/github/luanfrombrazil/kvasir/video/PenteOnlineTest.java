package io.github.luanfrombrazil.kvasir.video;

import io.github.luanfrombrazil.kvasir.bibliography.OnlineBooks;
import io.github.luanfrombrazil.kvasir.bibliography.Reference;
import io.github.luanfrombrazil.kvasir.project.GitHubSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.time.LocalDate;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Pente fino das buscas na rede: vídeos do YouTube, livros e artigos, repositórios do GitHub. */
@EnabledIfSystemProperty(named = "online", matches = "true")
class PenteOnlineTest {

    @Test
    void theOnlineSourcesAnswer() throws Exception {
        List<String> report = new ArrayList<>();
        YouTubeSource youtube = new YouTubeSource();
        for (String url : List.of("https://www.youtube.com/watch?v=01a-NKLSQsQ", "https://youtu.be/0_AdXG33I30",
                "https://www.youtube.com/watch?v=0LGbOS_wp3o&t=42s&list=PL123", "https://m.youtube.com/watch?v=2F7MId98DNg",
                "https://www.youtube.com/shorts/2F7MId98DNg", "https://www.youtube.com/embed/0LGbOS_wp3o",
                "https://www.youtube.com/watch?v=aaaaaaaaaaa", "https://www.youtube.com/watch?v=curto", "https://vimeo.com/123")) {
            long t0 = System.nanoTime();
            try {
                VideoSource.Info info = youtube.fetch(url);
                report.add(String.format("vídeo %s -> '%s' de '%s', %s, %s, miniatura %s (%d ms)", url, info.title(), info.channel(),
                        info.published(), info.duration(), info.thumbnailUrl() != null, (System.nanoTime() - t0) / 1_000_000));
            } catch (Exception e) {
                report.add("vídeo " + url + " -> recusou: " + e.getMessage());
            }
        }
        OnlineBooks books = new OnlineBooks();
        for (String query : List.of("Cálculo Stewart", "9788522112586", "8522112584", "978-85-221-1258-6",
                "10.1103/PhysRev.47.777", "https://doi.org/10.1038/nature14539", "Dom Casmurro Machado de Assis",
                "xqzwvkjh plorgnatz", "")) {
            long t0 = System.nanoTime();
            try {
                List<Reference> found = books.find(query);
                report.add(String.format("livro '%s' -> %d resultados (%d ms)%s", query, found.size(), (System.nanoTime() - t0) / 1_000_000,
                        found.isEmpty() ? "" : ": " + found.getFirst().title() + " / " + found.getFirst().author() + " / "
                                + found.getFirst().year() + " / isbn " + found.getFirst().isbn() + " / doi " + found.getFirst().doi()));
            } catch (Exception e) {
                report.add("livro '" + query + "' -> erro: " + e);
            }
        }
        GitHubSource github = new GitHubSource();
        for (String repo : List.of("https://github.com/torvalds/linux", "github.com/openjdk/jfx", "openjdk/jfx",
                "https://github.com/naoexiste-xyz/naoexiste-abc", "https://gitlab.com/x/y")) {
            try {
                var r = github.fetch(repo, LocalDate.now());
                report.add(String.format("repositório %s -> %s/%s, %d estrelas, ramo %s, commit '%s', readme %d caracteres", repo,
                        r.owner(), r.name(), r.stars(), r.branch(), r.commitMessage() == null ? null
                                : r.commitMessage().lines().findFirst().orElse(""), r.readme() == null ? 0 : r.readme().length()));
            } catch (Exception e) {
                report.add("repositório " + repo + " -> recusou: " + e.getMessage());
            }
        }
        Files.createDirectories(Path.of("target"));
        Files.write(Path.of("target", "pente-online.txt"), report);
    }
}
