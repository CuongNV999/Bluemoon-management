package com.bluemoon.util;

import com.bluemoon.dao.module5_payment.PaymentDAO;
import com.bluemoon.model.module5_payment.PaymentReceipt;
import com.bluemoon.service.module5_payment.StatisticService;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Writes payment statistics as an injection-safe XLSX workbook. */
public final class ExcelExporter {
    private ExcelExporter() {
    }

    public static void export(Path output, LocalDate from, LocalDate to,
                              StatisticService.Granularity granularity,
                              List<StatisticService.RevenuePoint> revenue,
                              List<PaymentReceipt> receipts,
                              List<PaymentDAO.BillSummary> debts) throws IOException {
        Objects.requireNonNull(output, "output");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(granularity, "granularity");
        Objects.requireNonNull(revenue, "revenue");
        Objects.requireNonNull(receipts, "receipts");
        Objects.requireNonNull(debts, "debts");

        Path parent = output.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (Workbook workbook = new XSSFWorkbook()) {
            CellStyle headerStyle = headerStyle(workbook);
            writeRevenueSheet(workbook, headerStyle, from, to, granularity, revenue);
            writeReceiptSheet(workbook, headerStyle, from, to, receipts);
            writeDebtSheet(workbook, headerStyle, debts);
            try (OutputStream outputStream = Files.newOutputStream(output)) {
                workbook.write(outputStream);
            }
        }
    }

    private static void writeRevenueSheet(Workbook workbook, CellStyle headerStyle,
                                          LocalDate from, LocalDate to,
                                          StatisticService.Granularity granularity,
                                          List<StatisticService.RevenuePoint> revenue) {
        Sheet sheet = workbook.createSheet("Doanh thu");
        sheet.createRow(0).createCell(0).setCellValue("DOANH THU THU TIỀN");
        sheet.createRow(1).createCell(0).setCellValue("Khoảng ngày");
        sheet.getRow(1).createCell(1).setCellValue(from.toString() + " - " + to);
        sheet.createRow(2).createCell(0).setCellValue("Nhóm");
        sheet.getRow(2).createCell(1).setCellValue(granularityLabel(granularity));
        Row header = sheet.createRow(4);
        headerCell(header, 0, "Kỳ", headerStyle);
        headerCell(header, 1, "Số tiền", headerStyle);
        int rowIndex = 5;
        for (StatisticService.RevenuePoint point : revenue) {
            Row row = sheet.createRow(rowIndex++);
            row.createCell(0).setCellValue(literal(point.period()));
            row.createCell(1).setCellValue(money(point.amount()));
        }
        sheet.createFreezePane(0, 5);
        sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(4, Math.max(4, rowIndex - 1), 0, 1));
        size(sheet, 2);
    }

    private static void writeReceiptSheet(Workbook workbook, CellStyle headerStyle,
                                          LocalDate from, LocalDate to,
                                          List<PaymentReceipt> receipts) {
        Sheet sheet = workbook.createSheet("Biên lai");
        sheet.createRow(0).createCell(0).setCellValue("BIÊN LAI THU TIỀN");
        sheet.createRow(1).createCell(0).setCellValue("Khoảng ngày");
        sheet.getRow(1).createCell(1).setCellValue(from.toString() + " - " + to);
        Row header = sheet.createRow(3);
        String[] columns = {"Mã biên lai", "Hóa đơn", "Phòng", "Người thu", "Số tiền",
                "Phương thức", "Ngày thu", "Ghi chú"};
        for (int i = 0; i < columns.length; i++) {
            headerCell(header, i, columns[i], headerStyle);
        }
        int rowIndex = 4;
        for (PaymentReceipt receipt : receipts) {
            Row row = sheet.createRow(rowIndex++);
            row.createCell(0).setCellValue(literal(receipt.receiptCode()));
            row.createCell(1).setCellValue(Integer.toString(receipt.billId()));
            row.createCell(2).setCellValue(literal(receipt.roomNumber()));
            row.createCell(3).setCellValue(literal(receipt.collectorName()));
            row.createCell(4).setCellValue(money(receipt.amountPaid()));
            row.createCell(5).setCellValue(literal(receipt.paymentMethod()));
            row.createCell(6).setCellValue(receipt.paymentDate() == null ? "" : receipt.paymentDate().toString());
            row.createCell(7).setCellValue(literal(receipt.notes()));
        }
        sheet.createFreezePane(0, 4);
        sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(3, Math.max(3, rowIndex - 1), 0, columns.length - 1));
        size(sheet, columns.length);
    }

    private static void writeDebtSheet(Workbook workbook, CellStyle headerStyle,
                                       List<PaymentDAO.BillSummary> debts) {
        Sheet sheet = workbook.createSheet("Công nợ hiện tại");
        sheet.createRow(0).createCell(0).setCellValue("ẢNH CHỤP CÔNG NỢ HIỆN TẠI");
        sheet.createRow(1).createCell(0).setCellValue("Ảnh chụp công nợ tại thời điểm xuất báo cáo; không phải số dư lịch sử");
        Row header = sheet.createRow(3);
        String[] columns = {"Hóa đơn", "Phòng", "Kỳ thu", "Hạn nộp", "Tổng tiền",
                "Đã nộp", "Còn nợ", "Trạng thái"};
        for (int i = 0; i < columns.length; i++) {
            headerCell(header, i, columns[i], headerStyle);
        }
        int rowIndex = 4;
        for (PaymentDAO.BillSummary bill : debts) {
            Row row = sheet.createRow(rowIndex++);
            row.createCell(0).setCellValue(Integer.toString(bill.billId()));
            row.createCell(1).setCellValue(literal(bill.roomNumber()));
            row.createCell(2).setCellValue(literal(bill.periodName()));
            row.createCell(3).setCellValue(bill.dueDate() == null ? "" : bill.dueDate().toString());
            row.createCell(4).setCellValue(money(bill.totalAmount()));
            row.createCell(5).setCellValue(money(bill.paidAmount()));
            row.createCell(6).setCellValue(money(bill.debtAmount()));
            row.createCell(7).setCellValue(literal(bill.paymentStatus()));
        }
        sheet.createFreezePane(0, 4);
        sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(3, Math.max(3, rowIndex - 1), 0, columns.length - 1));
        size(sheet, columns.length);
    }

    private static CellStyle headerStyle(Workbook workbook) {
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        CellStyle style = workbook.createCellStyle();
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setWrapText(true);
        return style;
    }

    private static void headerCell(Row row, int column, String value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private static String literal(String value) {
        return value == null ? "" : value;
    }

    private static String money(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

    private static String granularityLabel(StatisticService.Granularity granularity) {
        return switch (granularity) {
            case MONTH -> "Theo tháng";
            case QUARTER -> "Theo quý";
            case YEAR -> "Theo năm";
        };
    }

    private static void size(Sheet sheet, int columns) {
        for (int column = 0; column < columns; column++) {
            sheet.autoSizeColumn(column);
        }
    }
}
