package io.github.luanfrombrazil.secondbrain.app;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Compor documento without Unificar LaTeX: the PDFs of the notes, one after the other. */
final class PdfJoin {

    private PdfJoin() {
    }

    /**
     * Joins the PDFs into out, in order.
     *
     * @param pages receives how many pages each one has
     */
    static Path join(List<Path> pdfs, Path out, List<Integer> pages) throws IOException {
        PDFMergerUtility merger = new PDFMergerUtility();
        List<PDDocument> open = new java.util.ArrayList<>();
        try (PDDocument joined = new PDDocument()) {
            for (Path pdf : pdfs) {
                PDDocument document = Loader.loadPDF(pdf.toFile());
                open.add(document);
                pages.add(document.getNumberOfPages());
                merger.appendDocument(joined, document);
            }
            joined.save(out.toFile());
        } finally {
            for (PDDocument document : open) {
                document.close();
            }
        }
        return out;
    }

    /** Which of the PDFs the page (from 0) of the joined one came from; -1 past the end. */
    static int which(List<Integer> pages, int page) {
        int start = 0;
        for (int i = 0; i < pages.size(); i++) {
            start += pages.get(i);
            if (page < start) {
                return i;
            }
        }
        return -1;
    }

    /** How many pages come before the PDF of this index. */
    static int before(List<Integer> pages, int index) {
        int sum = 0;
        for (int i = 0; i < Math.max(0, index); i++) {
            sum += pages.get(i);
        }
        return sum;
    }
}
