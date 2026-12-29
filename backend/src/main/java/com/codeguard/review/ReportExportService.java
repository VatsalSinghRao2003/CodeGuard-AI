package com.codeguard.review;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

@Service
public class ReportExportService {
    private static final int MAX_PDF_FINDINGS = 2000;

    public byte[] exportPdf(Review review,
                            String repoName,
                            List<Finding> findings,
                            List<AnalysisToolResult> toolResults) {
        List<Finding> safeFindings = findings == null ? List.of() : findings;
        List<AnalysisToolResult> safeTools = toolResults == null ? List.of() : toolResults;
        String safeRepo = (repoName == null || repoName.isBlank()) ? "unknown" : repoName;

        try (PDDocument doc = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);

            PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

            PDPageContentStream cs = new PDPageContentStream(doc, page);
            try {
                float y = 790;
                cs.beginText();
                cs.setFont(bold, 18);
                cs.newLineAtOffset(45, y);
                cs.showText(sanitize("CodeGuard AI - Code Review Report"));
                cs.endText();
                y -= 28;

                y = writeLine(cs, regular, 10, 45, y, "Repository: " + safeRepo + " | Review ID: " + review.getId());
                y = writeLine(cs, regular, 10, 45, y, "Status: " + review.getStatus()
                        + " | Quality Score: " + (review.getQualityScore() == null ? "N/A" : review.getQualityScore() + "/100")
                        + " | Quality Gate: " + review.getQualityGateDecision());
                y = writeLine(cs, regular, 10, 45, y, "Files: " + review.getFilesAnalyzed()
                        + " | Lines: " + review.getLinesAnalyzed()
                        + " | AI Status: " + nullSafe(review.getAiStatus()) + " (" + nullSafe(review.getAiProviderUsed()) + ")");
                y = writeLine(cs, regular, 10, 45, y, "Severity: CRITICAL=" + review.getCriticalCount()
                        + " HIGH=" + review.getHighCount()
                        + " MEDIUM=" + review.getMediumCount()
                        + " LOW=" + review.getLowCount()
                        + " INFO=" + review.getInfoCount());
                y -= 10;

                y = writeLine(cs, bold, 12, 45, y, "Analysis Tool Execution");
                for (AnalysisToolResult tr : safeTools) {
                    if (y < 70) {
                        cs.close();
                        page = new PDPage(PDRectangle.A4);
                        doc.addPage(page);
                        cs = new PDPageContentStream(doc, page);
                        y = 790;
                    }
                    y = writeLine(cs, regular, 9, 50, y,
                            "- " + nullSafe(tr.getToolName()) + " [" + tr.getStatus() + "] findings=" + tr.getFindingsCount()
                                    + " (" + (tr.getDetails() == null ? "" : truncate(tr.getDetails(), 70)) + ")");
                }
                y -= 12;

                if (y < 100) {
                    cs.close();
                    page = new PDPage(PDRectangle.A4);
                    doc.addPage(page);
                    cs = new PDPageContentStream(doc, page);
                    y = 790;
                }

                y = writeLine(cs, bold, 12, 45, y, "Findings (" + safeFindings.size() + ")");
                int renderCount = Math.min(safeFindings.size(), MAX_PDF_FINDINGS);
                for (int i = 0; i < renderCount; i++) {
                    Finding f = safeFindings.get(i);
                    if (y < 90) {
                        cs.close();
                        page = new PDPage(PDRectangle.A4);
                        doc.addPage(page);
                        cs = new PDPageContentStream(doc, page);
                        y = 790;
                    }
                    y = writeLine(cs, bold, 9.5f, 50, y,
                            "[" + f.getSeverity() + "] " + truncate(nullSafe(f.getTitle()), 85));
                    y = writeLine(cs, regular, 8.5f, 55, y,
                            nullSafe(f.getFilePath()) + ":" + f.getStartLine() + " | " + f.getCategory() + " | " + nullSafe(f.getToolSource()));
                    if (f.getRemediation() != null && !f.getRemediation().isBlank()) {
                        y = writeLine(cs, regular, 8.5f, 55, y,
                                "Fix: " + truncate(f.getRemediation(), 95));
                    }
                    y -= 6;
                }

                if (safeFindings.size() > MAX_PDF_FINDINGS) {
                    if (y < 70) {
                        cs.close();
                        page = new PDPage(PDRectangle.A4);
                        doc.addPage(page);
                        cs = new PDPageContentStream(doc, page);
                        y = 790;
                    }
                    int omitted = safeFindings.size() - MAX_PDF_FINDINGS;
                    writeLine(cs, bold, 9.5f, 50, y,
                            "... and " + omitted + " additional finding(s) omitted from PDF. Export JSON for the complete list.");
                }
            } finally {
                if (cs != null) {
                    cs.close();
                }
            }

            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate PDF report", e);
        }
    }

    private String nullSafe(String s) {
        return s == null ? "" : s;
    }

    private float writeLine(PDPageContentStream cs, PDType1Font font, float size, float x, float y, String text) throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(sanitize(text));
        cs.endText();
        return y - (size + 5);
    }

    private String sanitize(String s) {
        if (s == null) return "";
        return s.replaceAll("[\\r\\n\\t]", " ")
                .replaceAll("[^\\x20-\\x7E]", "?");
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
