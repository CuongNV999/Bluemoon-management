package com.bluemoon.module5;

import com.bluemoon.dao.module5_payment.PaymentDAO;
import com.bluemoon.service.module5_payment.StatisticService;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.LocalDate;
import java.sql.SQLException;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class StatisticServiceTest {
    @TempDir Path temporary;
    private static class FakeDAO extends PaymentDAO {
        FakeDAO() { super(() -> { throw new SQLException("Unit test không dùng DB"); }); }
        @Override public List<RevenueRow> revenueByDate(LocalDate from, LocalDate to) {
            return List.of(new RevenueRow(LocalDate.of(2026, 1, 15), new BigDecimal("0.10")),
                    new RevenueRow(LocalDate.of(2026, 1, 31), new BigDecimal("0.20")),
                    new RevenueRow(LocalDate.of(2026, 3, 1), new BigDecimal("1000000.01"))).stream()
                    .filter(x -> !x.date().isBefore(from) && !x.date().isAfter(to)).toList();
        }
        @Override public List<BillSummary> listBills(String keyword, Integer periodId, boolean debtOnly) {
            return List.of(new BillSummary(6, "=SUM(A1)", "Tháng 10/2026", LocalDate.of(2026, 10, 25),
                    new BigDecimal("1555000"), BigDecimal.ZERO, new BigDecimal("1555000"), "Chưa nộp"));
        }
        @Override public List<com.bluemoon.model.module5_payment.PaymentReceipt> listReceipts(LocalDate from, LocalDate to) { return List.of(); }
    }
    @Test void fillsMissingMonthAndAddsMoneyExactly() throws Exception {
        var result = new StatisticService(new FakeDAO()).revenue(LocalDate.of(2026,1,1), LocalDate.of(2026,3,31), StatisticService.Granularity.MONTH);
        assertEquals(3, result.size());
        assertEquals(0, result.get(0).amount().compareTo(new BigDecimal("0.30")));
        assertEquals(0, result.get(1).amount().compareTo(BigDecimal.ZERO));
        assertEquals(0, result.get(2).amount().compareTo(new BigDecimal("1000000.01")));
    }
    @Test void groupsQuarterExactly() throws Exception {
        var result = new StatisticService(new FakeDAO()).revenue(LocalDate.of(2026,1,1), LocalDate.of(2026,6,30), StatisticService.Granularity.QUARTER);
        assertEquals(2, result.size());
        assertEquals(0, result.get(0).amount().compareTo(new BigDecimal("1000000.31")));
        assertEquals(0, result.get(1).amount().compareTo(BigDecimal.ZERO));
    }
    @Test void includesZeroYearAtRangeBoundary() throws Exception {
        var result = new StatisticService(new FakeDAO()).revenue(LocalDate.of(2025,12,31), LocalDate.of(2026,12,31), StatisticService.Granularity.YEAR);
        assertEquals(2, result.size()); assertEquals(0, result.get(0).amount().compareTo(BigDecimal.ZERO));
    }
    @Test void rejectsReversedDateRange() {
        assertThrows(IllegalArgumentException.class, () -> new StatisticService(new FakeDAO()).revenue(LocalDate.of(2026,2,1), LocalDate.of(2026,1,1), StatisticService.Granularity.MONTH));
    }
    @Test void createsReadableWorkbookWithoutFormulaInjection() throws Exception {
        Path report = temporary.resolve("report.xlsx");
        new StatisticService(new FakeDAO()).exportExcel(report, LocalDate.of(2026,1,1), LocalDate.of(2026,3,31), StatisticService.Granularity.MONTH);
        assertTrue(Files.size(report) > 1000);
        try (var in = Files.newInputStream(report); var book = new XSSFWorkbook(in)) {
            assertTrue(book.getNumberOfSheets() >= 3);
            boolean exactAmount = false, safeRoom = false;
            for (var sheet : book) for (var row : sheet) for (var cell : row) {
                assertNotEquals(org.apache.poi.ss.usermodel.CellType.FORMULA, cell.getCellType());
                if (cell.getCellType() == org.apache.poi.ss.usermodel.CellType.STRING) {
                    exactAmount |= cell.getStringCellValue().equals("1000000.01");
                    safeRoom |= cell.getStringCellValue().equals("=SUM(A1)");
                }
            }
            assertTrue(exactAmount, "Giữ nguyên giá trị tiền không qua double");
            assertTrue(safeRoom, "Dữ liệu bắt đầu '=' phải là chuỗi, không phải công thức");
        }
    }
    @Test void exportToDirectoryReportsIOException() {
        assertThrows(java.io.IOException.class, () -> new StatisticService(new FakeDAO()).exportExcel(temporary, LocalDate.of(2026,1,1), LocalDate.of(2026,3,31), StatisticService.Granularity.MONTH));
    }

    @Test void billsAndDebtsFilterSynchronizeWithBucketWindow() throws Exception {
        PaymentDAO multiPeriodDao = new PaymentDAO(() -> { throw new SQLException("Unit test không dùng DB"); }) {
            @Override public List<BillSummary> listBills(String keyword, Integer periodId, boolean debtOnly) {
                return List.of(
                        new BillSummary(1, "P101", "Tháng 09/2026", LocalDate.of(2026, 9, 25),
                                new BigDecimal("1000"), new BigDecimal("1000"), BigDecimal.ZERO, "Đã nộp"),
                        new BillSummary(2, "P102", "Tháng 10/2026", LocalDate.of(2026, 10, 25),
                                new BigDecimal("2000"), new BigDecimal("500"), new BigDecimal("1500"), "Còn nợ"),
                        new BillSummary(3, "P103", "Tháng 12/2026", LocalDate.of(2026, 12, 25),
                                new BigDecimal("3000"), BigDecimal.ZERO, new BigDecimal("3000"), "Chưa nộp"));
            }
        };
        StatisticService svc = new StatisticService(multiPeriodDao);
        // Theo tháng 10/2026: chỉ lấy hóa đơn tháng 10
        assertEquals(List.of(2), svc.billsInRange(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), StatisticService.Granularity.MONTH)
                .stream().map(PaymentDAO.BillSummary::billId).toList());
        // Theo quý với ngày 10/2026 -> cả Quý 4/2026 (tháng 10 + tháng 12)
        assertEquals(List.of(2, 3), svc.billsInRange(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), StatisticService.Granularity.QUARTER)
                .stream().map(PaymentDAO.BillSummary::billId).toList());
        assertEquals(List.of(2, 3), svc.debtsInRange(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), StatisticService.Granularity.QUARTER)
                .stream().map(PaymentDAO.BillSummary::billId).toList());
        // Theo năm 2026: lấy cả 3 hóa đơn (9, 10, 12) và 2 công nợ
        assertEquals(3, svc.billsInRange(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 15), StatisticService.Granularity.YEAR).size());
        assertEquals("2026-Q3 → 2026-Q4", StatisticService.rangeSummary(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 10, 31), StatisticService.Granularity.QUARTER));
    }
}
