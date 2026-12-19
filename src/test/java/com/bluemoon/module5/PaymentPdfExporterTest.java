package com.bluemoon.module5;

import com.bluemoon.model.module5_payment.PaymentReceipt;
import com.bluemoon.util.PaymentPdfExporter;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentPdfExporterTest {
    @Test
    void exportsEmbeddedUnicodeReceiptWithPagination() throws Exception {
        Path output = Files.createTempFile("bluemoon-payment-", ".pdf");
        try {
            String notes = IntStream.range(0, 160)
                    .mapToObj(index -> "Lần ghi chú " + index + ": Người nộp tiền xác nhận đã đóng phí vệ sinh và phí quản lý căn hộ.")
                    .collect(Collectors.joining(" "));
            PaymentReceipt receipt = new PaymentReceipt(
                    17,
                    "BL-20261109-0017",
                    42,
                    3,
                    new BigDecimal("1234567.89"),
                    "Tiền mặt",
                    LocalDate.of(2026, 11, 9),
                    notes,
                    "A-1208",
                    "Đặng Thị Lệ Chi");

            PaymentPdfExporter.exportReceipt(output, receipt);
            byte[] pdf = Files.readAllBytes(output);
            String structure = new String(pdf, StandardCharsets.ISO_8859_1);

            assertTrue(structure.startsWith("%PDF-1.4\n"));
            assertTrue(structure.contains("/Subtype /Type0"));
            assertTrue(structure.contains("/Subtype /CIDFontType2"));
            assertTrue(structure.contains("/CIDToGIDMap /Identity"));
            assertTrue(structure.contains("/ToUnicode"));
            assertTrue(structure.contains("/FontFile2"));
            assertTrue(structure.contains("/W ["));
            assertTrue(count(structure, "/Type /Page ") >= 2);
            assertTrue(structure.contains("xref\n"));
            assertTrue(structure.contains("startxref\n"));

            if (Files.isExecutable(Path.of("/usr/bin/pdftotext"))) {
                Path textOutput = Files.createTempFile("bluemoon-payment-text-", ".txt");
                try {
                    Process process = new ProcessBuilder("/usr/bin/pdftotext", output.toString(), textOutput.toString())
                            .redirectErrorStream(true)
                            .start();
                    assertTrue(process.waitFor() == 0, "pdftotext could not parse exported PDF");
                    String extracted = Files.readString(textOutput);
                    assertTrue(extracted.contains("BIÊN LAI THU TIỀN"));
                    assertTrue(extracted.contains("Đặng Thị Lệ Chi"));
                    assertTrue(extracted.contains("Người nộp tiền"));
                } finally {
                    Files.deleteIfExists(textOutput);
                }
            }
        } finally {
            Files.deleteIfExists(output);
        }
    }

    private static int count(String value, String token) {
        int count = 0;
        for (int index = 0; (index = value.indexOf(token, index)) >= 0; index += token.length()) {
            count++;
        }
        return count;
    }
}
