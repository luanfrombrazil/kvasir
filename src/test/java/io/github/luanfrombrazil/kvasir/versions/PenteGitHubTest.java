package io.github.luanfrombrazil.kvasir.versions;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.*;
import java.util.*;

/** Pente fino com o GitHub de verdade, numa cópia do acervo: só leitura lá (nada é enviado). */
@EnabledIfSystemProperty(named = "github", matches = "true")
class PenteGitHubTest {

    @Test
    void theRealRepositoryReadsAndDownloads() throws Exception {
        Path root = Path.of(System.getProperty("github.clone"));
        List<String> report = new ArrayList<>();
        VaultVersions versions = new VaultVersions(root, () -> null, () -> "Teste");
        report.add("começado: " + versions.started());
        long t0 = System.nanoTime();
        VaultVersions.Status vault = versions.vaultStatus(true);
        report.add("acervo com fetch: " + vault + " texto='" + vault.text() + "' ação=" + vault.action() + " em " + (System.nanoTime() - t0) / 1_000_000 + " ms");
        List<VaultVersions.Line> lines = new ArrayList<>();
        try (var folders = Files.list(root)) {
            for (Path folder : folders.filter(Files::isDirectory).filter(p -> !p.getFileName().toString().startsWith(".")).sorted().toList()) {
                lines.add(new VaultVersions.Line(folder.getFileName().toString(), folder.getFileName().toString(), folder, Map.of()));
            }
        }
        for (VaultVersions.Line line : lines) {
            t0 = System.nanoTime();
            VaultVersions.Status status = versions.status(line, true);
            report.add("trilha " + line.name() + ": " + status.text() + " ação=" + status.action() + " problema=" + status.problem()
                    + " do autor=" + versions.fromAuthor(line.folder()) + " em " + (System.nanoTime() - t0) / 1_000_000 + " ms");
            List<VaultVersions.Version> history = versions.history(line.folder(), 5);
            report.add("  histórico: " + history.size() + " versões; última: " + (history.isEmpty() ? "-" : history.getFirst().when() + " " + history.getFirst().message()));
        }
        // Baixar sem nada novo, e com uma mudança local não salva numa nota (local apenas).
        VaultVersions.Line math = lines.stream().filter(l -> l.name().equals("matematica")).findFirst().orElseThrow();
        try {
            versions.download(math, id -> id);
            report.add("baixar matemática sem novidades: ok; depois " + versions.status(math, false).text());
        } catch (Exception e) {
            report.add("baixar matemática: " + e.getMessage());
        }
        Files.createDirectories(Path.of("target"));
        Files.write(Path.of("target", "pente-github.txt"), report);
        Path note;
        try (var files = Files.walk(math.folder())) {
            note = files.filter(p -> p.toString().endsWith(".yaml")).findFirst().orElseThrow();
        }
        Files.writeString(note, Files.readString(note) + "\n% mudança local de teste\n");
        report.add("com mudança local: " + versions.status(math, false).text() + " ação=" + versions.status(math, false).action());
        // Volta a mudança de teste pelo git, como estava.
        new Git(root, null).run("checkout", "--", root.relativize(note).toString());
        report.add("depois de desfazer: " + versions.status(math, false).text());
        Files.write(Path.of("target", "pente-github.txt"), report);
        Files.createDirectories(Path.of("target"));
        
    }
}
