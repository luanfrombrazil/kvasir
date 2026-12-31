package io.github.luanfrombrazil.kvasir.note;

import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.Reports;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Pente fino da compilação: notas de todo tipo com o preâmbulo padrão, em pasta com espaço e acento. */
class PenteLatexTest {

    @TempDir
    Path root;

    @Test
    void everyKindOfNoteCompiles() throws Exception {
        Optional<TectonicCompiler> found = TectonicCompiler.find();
        // Without Tectonic nor a TeX of the machine there is nothing to compile with.
        assumeTrue(found.isPresent(), "nenhum compilador de LaTeX nesta máquina");
        List<String> report = new ArrayList<>();
        TectonicCompiler compiler = found.get();
        report.add("compilador: " + compiler.executable() + " " + TectonicCompiler.engine());
        Path folder = Files.createDirectories(root.resolve("Cálculo Diferencial").resolve("Módulo 1"));
        Map<String, String> notes = new LinkedHashMap<>();
        notes.put("Acentos", "Ação, coração, pão, maçã, “aspas”, — travessão, ½, °C, € e ß.\n");
        notes.put("Matemática", "\\begin{align}\n f(x) &= \\int_0^x e^{-t^2}\\,dt \\\\\n \\lim_{h\\to0}\\frac{f(x+h)-f(x)}{h} &= f'(x)\n\\end{align}\n\\[\\sum_{n=1}^\\infty \\frac1{n^2}=\\frac{\\pi^2}6\\]\n");
        notes.put("Tabela", "\\begin{tabular}{|l|c|r|}\\hline a & b & c\\\\\\hline 1 & 2 & 3\\\\\\hline\\end{tabular}\n");
        notes.put("Listas", "\\begin{itemize}\\item um\\item dois\\begin{enumerate}\\item três\\end{enumerate}\\end{itemize}\n");
        notes.put("Link de nota", "Veja \\nota{Derivadas}{a nota das derivadas} e \\href{https://example.org}{um site}.\n");
        notes.put("Citação", "Como diz \\cite{stewart}, limites vêm antes.\n");
        notes.put("Figura", "\\begin{figure}[h]\\centering\\includegraphics[width=3cm]{figura.png}\\caption{Uma figura}\\end{figure}\n");
        notes.put("Emoji", "Um emoji 😀 e um ideograma 漢.\n");
        notes.put("Título com símbolos & 100% _x_ #1", "Texto.\n");
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 400; i++) {
            longText.append("\\section{Seção ").append(i).append("}\nTexto longo com $x^").append(i % 9).append("$ e ").append("palavras. ".repeat(20)).append("\n\n");
        }
        notes.put("Nota longa", longText.toString());
        notes.put("Vazia", "");
        notes.put("Erro: comando desconhecido", "Isto \\comandoquenaoexiste{} quebra.\n");
        notes.put("Erro: chave aberta", "Texto \\textbf{sem fechar.\n");
        notes.put("Erro: arquivo que falta", "\\input{naoexiste}\n");
        notes.put("Erro: imagem que falta", "\\includegraphics{naoexiste.png}\n");
        notes.put("Erro: matemática fora", "x^2 fora do modo matemático.\n");
        Files.writeString(folder.resolve("bibliografia.bib"), "@book{stewart, author={James Stewart}, title={Cálculo}, year={2013}, publisher={Cengage}}\n");
        for (var note : notes.entrySet()) {
            String file = note.getKey().replaceAll("[^A-Za-zÀ-ÿ0-9 ]", "").strip().replace(' ', '-') + ".tex";
            Path tex = folder.resolve(file);
            if (note.getKey().equals("Figura")) {
                Path pictures = Files.createDirectories(folder.resolve(file.replace(".tex", "")));
                byte[] png = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAQAAAAEAQMAAACTPww9AAAAIGNIUk0AAHomAACAhAAA+gAAAIDoAAB1MAAA6mAAADqYAAAXcJy6UTwAAAADUExURf8AABniCTcAAAAHdElNRQfqDB4PIxJIcR79AAAAJXRFWHRkYXRlOmNyZWF0ZQAyMDI2LTEyLTMwVDE1OjM1OjE4KzAwOjAwPIrrmAAAACV0RVh0ZGF0ZTptb2RpZnkAMjAyNi0xMi0zMFQxNTozNToxOCswMDowME3XUyQAAAAodEVYdGRhdGU6dGltZXN0YW1wADIwMjYtMTItMzBUMTU6MzU6MTgrMDA6MDAawnL7AAAAC0lEQVQI12NggAAAAAgAAS8g3TEAAAAASUVORK5CYII=");
                Files.write(pictures.resolve("figura.png"), png);
            }
            String body = note.getValue().isEmpty() ? NoteDocument.EMPTY_SOURCE
                    : "\\begin{document}\n\\maketitle\n" + note.getValue() + "\\end{document}";
            String content = NoteDocument.compose(Track.DEFAULT_PREAMBLE, note.getKey(), body);
            Files.writeString(tex, content);
            long t0 = System.nanoTime();
            TectonicCompiler.Result result = compiler.compile(tex, root.resolve("saida").resolve(file.replace(".tex", "")));
            long ms = (System.nanoTime() - t0) / 1_000_000;
            boolean shouldFail = note.getKey().startsWith("Erro");
            String problems = result.problems().stream().map(p -> "linha " + p.line() + ": " + p.message()).toList().toString();
            String line = String.format("%s %s em %d ms%s", note.getKey(), result.succeeded() ? "COMPILOU" : "FALHOU", ms,
                    result.succeeded() ? "" : " " + problems);
            if (result.succeeded() == shouldFail) {
                line = "PROBLEMA " + line;
            }
            if (!result.succeeded() && result.problems().stream().noneMatch(p -> p.line() > 0) && shouldFail) {
                line += "  (sem a linha do erro)";
            }
            if (!result.succeeded() && result.problems().isEmpty()) {
                line += "  (sem mensagem; log: " + result.log().lines().filter(l -> l.contains("rror")).limit(3).toList() + ")";
            }
            if (result.succeeded() && Files.exists(result.pdf().resolveSibling(file.replace(".tex", ".synctex.gz")))) {
                line += " com synctex";
            }
            if (result.succeeded() && note.getKey().equals("Citação")) {
                String text = new String(Files.readAllBytes(result.pdf()), java.nio.charset.StandardCharsets.ISO_8859_1);
                line += text.contains("Stewart") || result.log().contains("bibtex") ? " (com referências)" : " (referências?)";
            }
            report.add(line);
        }
        Reports.write("pente-latex.txt", report);
    }
}
