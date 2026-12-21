package com.bluemoon.util;

import com.bluemoon.model.module5_payment.PaymentReceipt;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Writes selectable Unicode payment receipts without depending on a PDF library.
 *
 * <p>The bundled TrueType font is embedded as a full CIDFontType2 descendant of
 * a Type0 Identity-H font. Text is emitted as glyph IDs, while the generated
 * ToUnicode CMap preserves copy/search behavior for Vietnamese and other
 * Unicode text.</p>
 */
public final class PaymentPdfExporter {
    private static final String FONT_RESOURCE = "/fonts/datlk/DejaVuSans.ttf";
    private static final float PAGE_WIDTH = 595f;
    private static final float PAGE_HEIGHT = 842f;
    private static final float MARGIN = 54f;
    private static final float CONTENT_WIDTH = PAGE_WIDTH - (2f * MARGIN);
    private static final FontRenderContext FONT_RENDER_CONTEXT =
            new FontRenderContext(null, true, true);
    private static final Font BASE_FONT = loadBundledFont();

    private PaymentPdfExporter() {
    }

    /** Writes one payment receipt to {@code path}. */
    public static void exportReceipt(Path path, PaymentReceipt receipt) throws IOException {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(receipt, "receipt");
        writePdf(path, receiptPages(receipt));
    }

    /**
     * Writes a simple paginated text report using the same embedded Unicode PDF
     * writer as receipts. Each supplied line is wrapped to the printable page
     * width; explicit empty lines are retained.
     */
    public static void exportReport(Path path, String title, List<String> lines) throws IOException {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(lines, "lines");

        Font bodyFont = font(11f);
        List<PageLayout> pages = new ArrayList<>();
        PageLayout page = new PageLayout();
        pages.add(page);
        page.items.add(new TextItem(normalize(title), MARGIN, 790f, 18f, 0.118f, 0.227f, 0.541f));
        float y = 750f;
        for (String sourceLine : lines) {
            for (String wrapped : wrapText(sourceLine, bodyFont, CONTENT_WIDTH)) {
                if (y < 72f) {
                    page = new PageLayout();
                    pages.add(page);
                    page.items.add(new TextItem(normalize(title) + " (tiếp)", MARGIN, 790f,
                            15f, 0.118f, 0.227f, 0.541f));
                    y = 750f;
                }
                page.items.add(new TextItem(wrapped, MARGIN, y, 11f,
                        0.10f, 0.10f, 0.12f));
                y -= 16f;
            }
            y -= 3f;
        }
        writePdf(path, pages);
    }

    /** Xuất phiếu báo thu phí / nhắc nợ PDF kèm mã VietQR quét thanh toán trực tiếp. */
    public static void exportPaymentNoticeWithQr(
            Path path,
            String roomNumber,
            String ownerName,
            String periodName,
            String dueDateText,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal debtAmount,
            String bankName,
            String bankBin,
            String accountNo,
            String accountName) throws IOException {
        Objects.requireNonNull(path, "path");
        String purpose = "BM " + sanitizeRoom(roomNumber) + " " + sanitizeRoom(periodName);
        String qrPayload = QrCodeGenerator.buildVietQrPayload(bankBin, accountNo, debtAmount, purpose);
        boolean[][] qrMatrix = QrCodeGenerator.encode(qrPayload);

        PageLayout page = new PageLayout();
        page.rects.add(new RectItem(0f, 765f, PAGE_WIDTH, 77f, 0.027f, 0.204f, 0.380f));
        page.items.add(new TextItem("PHIẾU BÁO NỘP PHÍ CHUNG CƯ", MARGIN, 804f, 18f, 1f, 1f, 1f));
        page.items.add(new TextItem("BLUE MOON MANAGEMENT — THÔNG BÁO CÔNG NỢ & VIETQR", MARGIN, 782f, 9.5f, 0.85f, 0.91f, 0.98f));

        float y = 730f;
        List<Field> rows = List.of(
                new Field("Căn hộ", text(roomNumber)),
                new Field("Chủ hộ", text(ownerName == null || ownerName.isBlank() ? "Chưa cập nhật" : ownerName)),
                new Field("Kỳ thu phí", text(periodName)),
                new Field("Hạn thanh toán", text(dueDateText)),
                new Field("Tổng phải nộp", money(totalAmount)),
                new Field("Đã thanh toán", money(paidAmount)),
                new Field("Số tiền còn nợ", money(debtAmount))
        );
        for (Field row : rows) {
            page.items.add(new TextItem(row.label(), MARGIN, y, 10.5f, 0.118f, 0.227f, 0.541f));
            boolean isDebt = "Số tiền còn nợ".equals(row.label());
            page.items.add(new TextItem(row.value(), 188f, y, isDebt ? 13f : 11f,
                    isDebt ? 0.714f : 0.10f, isDebt ? 0.098f : 0.10f, isDebt ? 0.196f : 0.12f));
            y -= 24f;
        }

        // Hộp VietQR bên dưới
        page.rects.add(new RectItem(MARGIN, 290f, CONTENT_WIDTH, 220f, 0.945f, 0.965f, 0.988f));
        page.items.add(new TextItem("QUÉT MÃ VIETQR ĐỂ THANH TOÁN NHANH", MARGIN + 16f, 486f, 12f, 0.027f, 0.204f, 0.380f));
        page.items.add(new TextItem("Ngân hàng: " + text(bankName) + " (BIN " + text(bankBin) + ")", MARGIN + 16f, 456f, 10.5f, 0.10f, 0.10f, 0.12f));
        page.items.add(new TextItem("Số tài khoản: " + text(accountNo), MARGIN + 16f, 434f, 10.5f, 0.10f, 0.10f, 0.12f));
        page.items.add(new TextItem("Chủ tài khoản: " + text(accountName), MARGIN + 16f, 412f, 10.5f, 0.10f, 0.10f, 0.12f));
        page.items.add(new TextItem("Nội dung CK: " + text(purpose), MARGIN + 16f, 390f, 10.5f, 0.118f, 0.227f, 0.541f));
        page.items.add(new TextItem("Số tiền tự động điền đúng phần còn nợ trên hóa đơn.", MARGIN + 16f, 340f, 9.5f, 0.35f, 0.38f, 0.43f));

        float qrBoxSize = 156f;
        float qrX = MARGIN + CONTENT_WIDTH - qrBoxSize - 16f;
        float qrY = 320f;
        page.rects.add(new RectItem(qrX - 6f, qrY - 6f, qrBoxSize + 12f, qrBoxSize + 12f, 1f, 1f, 1f));
        float cell = qrBoxSize / qrMatrix.length;
        for (int r = 0; r < qrMatrix.length; r++) {
            for (int c = 0; c < qrMatrix.length; c++) {
                if (qrMatrix[r][c]) {
                    float px = qrX + c * cell;
                    float py = qrY + (qrMatrix.length - 1 - r) * cell;
                    page.rects.add(new RectItem(px, py, cell + 0.05f, cell + 0.05f, 0.06f, 0.09f, 0.16f));
                }
            }
        }

        page.items.add(new TextItem("Ban Quản lý Chung cư BlueMoon — Mọi thắc mắc vui lòng gửi qua Cổng Cư Dân.", MARGIN, 240f, 9.5f, 0.35f, 0.38f, 0.43f));
        writePdf(path, List.of(page));
    }

    public static int exportBatchDebtNotices(
            Path outputDirectory,
            List<DebtNoticeRequest> notices,
            String bankName,
            String bankBin,
            String accountNo,
            String accountName) throws IOException {
        Objects.requireNonNull(outputDirectory, "outputDirectory");
        Files.createDirectories(outputDirectory);
        int count = 0;
        for (DebtNoticeRequest n : notices) {
            if (n.debtAmount() == null || n.debtAmount().signum() <= 0) {
                continue;
            }
            String safeRoom = n.roomNumber().replaceAll("[^A-Za-z0-9_-]", "");
            Path outFile = outputDirectory.resolve("PhieuBaoThu_" + safeRoom + "_Bill" + n.billId() + ".pdf");
            exportPaymentNoticeWithQr(
                    outFile, n.roomNumber(), n.ownerName(), n.periodName(), n.dueDateText(),
                    n.totalAmount(), n.paidAmount(), n.debtAmount(),
                    bankName, bankBin, accountNo, accountName
            );
            count++;
        }
        return count;
    }

    public record DebtNoticeRequest(
            int billId,
            String roomNumber,
            String ownerName,
            String periodName,
            String dueDateText,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal debtAmount
    ) {
    }

    private static String sanitizeRoom(String raw) {
        if (raw == null) return "";
        String norm = Normalizer.normalize(raw, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .replace('đ', 'd').replace('Đ', 'D');
        return norm.replaceAll("[^A-Za-z0-9_-]", "");
    }

    private static List<PageLayout> receiptPages(PaymentReceipt receipt) {
        List<PageLayout> pages = new ArrayList<>();
        PageLayout page = new PageLayout();
        pages.add(page);
        page.items.add(new TextItem("BIÊN LAI THU TIỀN", MARGIN, 790f, 20f,
                0.118f, 0.227f, 0.541f));
        page.items.add(new TextItem("BLUE MOON MANAGEMENT", MARGIN, 770f, 9f,
                0.35f, 0.38f, 0.43f));

        float y = 736f;
        List<Field> fields = List.of(
                new Field("Mã biên lai", text(receipt.receiptCode())),
                new Field("Mã hóa đơn", Integer.toString(receipt.billId())),
                new Field("Phòng", text(receipt.roomNumber())),
                new Field("Người thu", text(receipt.collectorName())),
                new Field("Ngày thu", receipt.paymentDate() == null ? "" : receipt.paymentDate().toString()),
                new Field("Phương thức", text(receipt.paymentMethod()))
        );
        for (Field field : fields) {
            List<String> values = wrapText(field.value(), font(11f), 350f);
            if (values.isEmpty()) {
                values = List.of("");
            }
            for (int index = 0; index < values.size(); index++) {
                if (y < 105f) {
                    page = continuationPage(pages, receipt);
                    y = 748f;
                }
                if (index == 0) {
                    page.items.add(new TextItem(field.label(), MARGIN, y, 10f,
                            0.118f, 0.227f, 0.541f));
                }
                page.items.add(new TextItem(values.get(index), 184f, y, 11f,
                        0.10f, 0.10f, 0.12f));
                y -= 16f;
            }
            y -= 7f;
        }

        if (y < 125f) {
            page = continuationPage(pages, receipt);
            y = 748f;
        }
        page.items.add(new TextItem("Số tiền", MARGIN, y, 11f,
                0.118f, 0.227f, 0.541f));
        page.items.add(new TextItem(money(receipt.amountPaid()), 184f, y, 14f,
                0.118f, 0.227f, 0.541f));
        y -= 31f;

        if (y < 110f) {
            page = continuationPage(pages, receipt);
            y = 748f;
        }
        page.items.add(new TextItem("Ghi chú", MARGIN, y, 11f,
                0.118f, 0.227f, 0.541f));
        y -= 20f;
        List<String> notes = wrapText(receipt.notes(), font(11f), CONTENT_WIDTH);
        for (String note : notes) {
            if (y < 74f) {
                page = continuationPage(pages, receipt);
                y = 748f;
            }
            page.items.add(new TextItem(note, MARGIN, y, 11f,
                    0.10f, 0.10f, 0.12f));
            y -= 16f;
        }
        return pages;
    }

    private static PageLayout continuationPage(List<PageLayout> pages, PaymentReceipt receipt) {
        PageLayout page = new PageLayout();
        pages.add(page);
        page.items.add(new TextItem("BIÊN LAI THU TIỀN (tiếp)", MARGIN, 790f, 16f,
                0.118f, 0.227f, 0.541f));
        page.items.add(new TextItem("Mã biên lai: " + text(receipt.receiptCode()), MARGIN, 770f, 9f,
                0.35f, 0.38f, 0.43f));
        return page;
    }

    private static void writePdf(Path path, List<PageLayout> pages) throws IOException {
        if (pages.isEmpty()) {
            pages = List.of(new PageLayout());
        }
        List<byte[]> contentStreams = new ArrayList<>(pages.size());
        GlyphEncoder glyphEncoder = new GlyphEncoder();
        for (PageLayout page : pages) {
            contentStreams.add(renderPage(page, glyphEncoder));
        }

        int catalogObject = 1;
        int pagesObject = 2;
        int type0Object = 3;
        int cidFontObject = 4;
        int descriptorObject = 5;
        int fontFileObject = 6;
        int toUnicodeObject = 7;
        int nextObject = 8;
        int[] pageObjects = new int[pages.size()];
        int[] contentObjects = new int[pages.size()];
        for (int index = 0; index < pages.size(); index++) {
            pageObjects[index] = nextObject++;
            contentObjects[index] = nextObject++;
        }

        List<byte[]> objects = new ArrayList<>(Collections.nCopies(nextObject, null));
        objects.set(catalogObject, ascii("<< /Type /Catalog /Pages " + pagesObject + " 0 R >>"));
        StringBuilder kids = new StringBuilder("[");
        for (int pageObject : pageObjects) {
            kids.append(pageObject).append(" 0 R ");
        }
        kids.append(']');
        objects.set(pagesObject, ascii("<< /Type /Pages /Kids " + kids + " /Count " + pages.size() + " >>"));
        objects.set(type0Object, ascii("<< /Type /Font /Subtype /Type0 /BaseFont /DejaVuSans"
                + " /Encoding /Identity-H /DescendantFonts [" + cidFontObject + " 0 R]"
                + " /ToUnicode " + toUnicodeObject + " 0 R >>"));
        objects.set(cidFontObject, ascii("<< /Type /Font /Subtype /CIDFontType2 /BaseFont /DejaVuSans"
                + " /CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >>"
                + " /FontDescriptor " + descriptorObject + " 0 R /DW 600 /W "
                + glyphEncoder.widthArray() + " /CIDToGIDMap /Identity >>"));
        objects.set(descriptorObject, ascii("<< /Type /Font /FontName /DejaVuSans /Flags 32"
                + " /FontBBox [-1024 -400 2000 1200] /ItalicAngle 0 /Ascent 928"
                + " /Descent -236 /CapHeight 729 /StemV 80 /FontFile2 "
                + fontFileObject + " 0 R >>"));
        objects.set(fontFileObject, streamObject(glyphEncoder.fontBytes()));
        objects.set(toUnicodeObject, streamObject(ascii(glyphEncoder.toUnicodeCMap())));

        for (int index = 0; index < pages.size(); index++) {
            objects.set(pageObjects[index], ascii("<< /Type /Page /Parent " + pagesObject + " 0 R"
                    + " /MediaBox [0 0 595 842] /Resources << /Font << /F1 "
                    + type0Object + " 0 R >> >> /Contents " + contentObjects[index] + " 0 R >>"));
            objects.set(contentObjects[index], streamObject(contentStreams.get(index)));
        }

        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        ByteArrayOutputStream pdf = new ByteArrayOutputStream(900_000);
        pdf.writeBytes(ascii("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n"));
        int[] offsets = new int[objects.size()];
        for (int objectNumber = 1; objectNumber < objects.size(); objectNumber++) {
            offsets[objectNumber] = pdf.size();
            pdf.writeBytes(ascii(objectNumber + " 0 obj\n"));
            pdf.writeBytes(objects.get(objectNumber));
            pdf.writeBytes(ascii("\nendobj\n"));
        }
        int xrefOffset = pdf.size();
        pdf.writeBytes(ascii("xref\n0 " + objects.size() + "\n"));
        pdf.writeBytes(ascii("0000000000 65535 f \n"));
        for (int objectNumber = 1; objectNumber < objects.size(); objectNumber++) {
            pdf.writeBytes(ascii(String.format(Locale.ROOT, "%010d 00000 n \n", offsets[objectNumber])));
        }
        pdf.writeBytes(ascii("trailer\n<< /Size " + objects.size() + " /Root "
                + catalogObject + " 0 R >>\nstartxref\n" + xrefOffset + "\n%%EOF\n"));
        Files.write(path, pdf.toByteArray());
    }

    private static byte[] renderPage(PageLayout page, GlyphEncoder encoder) {
        StringBuilder content = new StringBuilder(4_096);
        content.append("q\n");
        for (RectItem rect : page.rects) {
            content.append(format(rect.red())).append(' ').append(format(rect.green())).append(' ')
                    .append(format(rect.blue())).append(" rg\n")
                    .append(format(rect.x())).append(' ').append(format(rect.y())).append(' ')
                    .append(format(rect.width())).append(' ').append(format(rect.height())).append(" re f\n");
        }
        for (TextItem item : page.items) {
            content.append(format(item.red())).append(' ').append(format(item.green())).append(' ')
                    .append(format(item.blue())).append(" rg\nBT\n/F1 ")
                    .append(format(item.size())).append(" Tf\n1 0 0 1 ")
                    .append(format(item.x())).append(' ').append(format(item.baseline()))
                    .append(" Tm\n<").append(encoder.encode(item.text())).append("> Tj\nET\n");
        }
        content.append("Q\n");
        return ascii(content.toString());
    }

    private static byte[] streamObject(byte[] data) {
        ByteArrayOutputStream stream = new ByteArrayOutputStream(data.length + 64);
        stream.writeBytes(ascii("<< /Length " + data.length + " >>\nstream\n"));
        stream.writeBytes(data);
        stream.writeBytes(ascii("\nendstream"));
        return stream.toByteArray();
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static Font loadBundledFont() {
        try (InputStream input = PaymentPdfExporter.class.getResourceAsStream(FONT_RESOURCE)) {
            if (input == null) {
                throw new IllegalStateException("Missing bundled PDF font: " + FONT_RESOURCE);
            }
            return Font.createFont(Font.TRUETYPE_FONT, input);
        } catch (IOException | FontFormatException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static Font font(float size) {
        return BASE_FONT.deriveFont(Font.PLAIN, size);
    }

    private static String text(String value) {
        return value == null ? "" : normalize(value);
    }

    private static String money(BigDecimal amount) {
        return amount == null ? "" : amount.toPlainString();
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFC);
    }

    private static List<String> wrapText(String source, Font font, float maxWidth) {
        String normalized = normalize(source);
        String[] paragraphs = normalized.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        List<String> result = new ArrayList<>();
        for (String paragraph : paragraphs) {
            if (paragraph.isEmpty()) {
                result.add("");
                continue;
            }
            String[] words = paragraph.trim().split("\\s+");
            StringBuilder line = new StringBuilder();
            for (String word : words) {
                if (line.isEmpty()) {
                    if (textWidth(word, font) <= maxWidth) {
                        line.append(word);
                    } else {
                        List<String> pieces = splitLongWord(word, font, maxWidth);
                        result.addAll(pieces.subList(0, pieces.size() - 1));
                        line.append(pieces.get(pieces.size() - 1));
                    }
                } else if (textWidth(line + " " + word, font) <= maxWidth) {
                    line.append(' ').append(word);
                } else {
                    result.add(line.toString());
                    line.setLength(0);
                    if (textWidth(word, font) <= maxWidth) {
                        line.append(word);
                    } else {
                        List<String> pieces = splitLongWord(word, font, maxWidth);
                        result.addAll(pieces.subList(0, pieces.size() - 1));
                        line.append(pieces.get(pieces.size() - 1));
                    }
                }
            }
            if (!line.isEmpty()) {
                result.add(line.toString());
            }
        }
        return result.isEmpty() ? List.of("") : result;
    }

    private static List<String> splitLongWord(String word, Font font, float maxWidth) {
        List<String> pieces = new ArrayList<>();
        StringBuilder piece = new StringBuilder();
        for (int offset = 0; offset < word.length();) {
            int codePoint = word.codePointAt(offset);
            String candidate = piece + new String(Character.toChars(codePoint));
            if (!piece.isEmpty() && textWidth(candidate, font) > maxWidth) {
                pieces.add(piece.toString());
                piece.setLength(0);
            }
            piece.appendCodePoint(codePoint);
            offset += Character.charCount(codePoint);
        }
        if (!piece.isEmpty()) {
            pieces.add(piece.toString());
        }
        return pieces.isEmpty() ? List.of("") : pieces;
    }

    private static float textWidth(String value, Font font) {
        return (float) font.getStringBounds(value, FONT_RENDER_CONTEXT).getWidth();
    }

    private static String format(float value) {
        if (value == 0f) {
            return "0";
        }
        return String.format(Locale.ROOT, "%.3f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private record Field(String label, String value) {
    }

    private record TextItem(String text, float x, float baseline, float size,
                            float red, float green, float blue) {
    }

    private record RectItem(float x, float y, float width, float height,
                            float red, float green, float blue) {
    }

    private static final class PageLayout {
        private final List<RectItem> rects = new ArrayList<>();
        private final List<TextItem> items = new ArrayList<>();
    }

    private static final class GlyphEncoder {
        private final Map<Integer, String> unicodeByGlyph = new TreeMap<>();
        private final Map<Integer, Integer> widthByGlyph = new TreeMap<>();
        private final byte[] fontBytes;
        private final Font metricFont = font(1000f);

        private GlyphEncoder() {
            try (InputStream input = PaymentPdfExporter.class.getResourceAsStream(FONT_RESOURCE)) {
                if (input == null) {
                    throw new IllegalStateException("Missing bundled PDF font: " + FONT_RESOURCE);
                }
                fontBytes = input.readAllBytes();
            } catch (IOException exception) {
                throw new IllegalStateException("Unable to read bundled PDF font", exception);
            }
        }

        private String encode(String value) {
            String normalized = normalize(value);
            GlyphVector glyphVector = font(11f).createGlyphVector(FONT_RENDER_CONTEXT, normalized);
            GlyphVector metricVector = metricFont.createGlyphVector(FONT_RENDER_CONTEXT, normalized);
            StringBuilder encoded = new StringBuilder(glyphVector.getNumGlyphs() * 4);
            for (int index = 0; index < glyphVector.getNumGlyphs(); index++) {
                int glyph = glyphVector.getGlyphCode(index);
                if (glyph < 0 || glyph > 0xffff) {
                    throw new IllegalArgumentException("TrueType glyph ID exceeds PDF CID width: " + glyph);
                }
                int charIndex = glyphVector.getGlyphCharIndex(index);
                String unicode = normalized.isEmpty() ? "" : glyphUnicode(normalized, charIndex);
                unicodeByGlyph.putIfAbsent(glyph, unicode.isEmpty() ? "\u0000" : unicode);
                int width = Math.max(0, Math.round(metricVector.getGlyphMetrics(index).getAdvance()));
                widthByGlyph.putIfAbsent(glyph, width);
                encoded.append(String.format(Locale.ROOT, "%04X", glyph));
            }
            return encoded.toString();
        }

        private static String glyphUnicode(String text, int charIndex) {
            int safeIndex = Math.max(0, Math.min(charIndex, text.length() - 1));
            if (safeIndex > 0 && Character.isLowSurrogate(text.charAt(safeIndex))
                    && Character.isHighSurrogate(text.charAt(safeIndex - 1))) {
                safeIndex--;
            }
            int codePoint = text.codePointAt(safeIndex);
            return new String(Character.toChars(codePoint));
        }

        private byte[] fontBytes() {
            return fontBytes;
        }

        private String widthArray() {
            StringBuilder result = new StringBuilder("[");
            for (Map.Entry<Integer, Integer> entry : widthByGlyph.entrySet()) {
                result.append(entry.getKey()).append(" [").append(entry.getValue()).append("] ");
            }
            return result.append(']').toString();
        }

        private String toUnicodeCMap() {
            StringBuilder cmap = new StringBuilder(2_048);
            cmap.append("/CIDInit /ProcSet findresource begin\n"
                    + "12 dict begin\n"
                    + "begincmap\n"
                    + "/CIDSystemInfo << /Registry (Adobe) /Ordering (UCS) /Supplement 0 >> def\n"
                    + "/CMapName /Adobe-Identity-UCS def\n"
                    + "/CMapType 2 def\n"
                    + "1 begincodespacerange\n<0000> <FFFF>\nendcodespacerange\n");
            List<Map.Entry<Integer, String>> entries = new ArrayList<>(unicodeByGlyph.entrySet());
            for (int start = 0; start < entries.size(); start += 100) {
                int end = Math.min(start + 100, entries.size());
                cmap.append(end - start).append(" beginbfchar\n");
                for (int index = start; index < end; index++) {
                    Map.Entry<Integer, String> entry = entries.get(index);
                    cmap.append('<').append(String.format(Locale.ROOT, "%04X", entry.getKey()))
                            .append("> <").append(utf16Hex(entry.getValue())).append(">\n");
                }
                cmap.append("endbfchar\n");
            }
            cmap.append("endcmap\nCMapName currentdict /CMap defineresource pop\nend\nend");
            return cmap.toString();
        }

        private static String utf16Hex(String value) {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_16BE);
            StringBuilder result = new StringBuilder(bytes.length * 2);
            for (byte valueByte : bytes) {
                result.append(String.format(Locale.ROOT, "%02X", valueByte & 0xff));
            }
            return result.toString();
        }
    }
}
