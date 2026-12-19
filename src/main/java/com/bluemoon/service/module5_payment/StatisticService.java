package com.bluemoon.service.module5_payment;

import com.bluemoon.dao.module5_payment.PaymentDAO;
import com.bluemoon.model.module5_payment.PaymentReceipt;
import com.bluemoon.util.ExcelExporter;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Reporting and export operations based on receipt dates and current bill debt. */
public class StatisticService {
    public enum Granularity {
        MONTH, QUARTER, YEAR
    }

    public record RevenuePoint(String period, BigDecimal amount) {
    }

    private final PaymentDAO paymentDAO;

    public StatisticService() {
        this(new PaymentDAO());
    }

    public StatisticService(PaymentDAO paymentDAO) {
        this.paymentDAO = Objects.requireNonNull(paymentDAO, "paymentDAO");
    }

    public List<RevenuePoint> revenue(LocalDate from, LocalDate to, Granularity granularity)
            throws SQLException {
        validateRange(from, to, granularity);
        LocalDate firstBucket = bucketStart(from, granularity);
        LocalDate lastBucket = bucketStart(to, granularity);
        Map<LocalDate, BigDecimal> totals = new LinkedHashMap<>();
        for (LocalDate bucket = firstBucket; !bucket.isAfter(lastBucket); bucket = nextBucket(bucket, granularity)) {
            totals.put(bucket, BigDecimal.ZERO);
        }

        for (PaymentDAO.RevenueRow row : paymentDAO.revenueByDate(from, to)) {
            if (row.date() == null || row.amount() == null || row.date().isBefore(from) || row.date().isAfter(to)) {
                continue;
            }
            LocalDate bucket = bucketStart(row.date(), granularity);
            totals.computeIfPresent(bucket, (ignored, current) -> current.add(row.amount()));
        }

        List<RevenuePoint> result = new ArrayList<>(totals.size());
        for (Map.Entry<LocalDate, BigDecimal> entry : totals.entrySet()) {
            result.add(new RevenuePoint(label(entry.getKey(), granularity), entry.getValue()));
        }
        return result;
    }

    public List<PaymentDAO.BillSummary> debts(String keyword, Integer periodId) throws SQLException {
        return paymentDAO.listBills(keyword, periodId, true);
    }

    /** Returns bills whose fee period falls within the same bucket window used by revenue charts. */
    public List<PaymentDAO.BillSummary> billsInRange(LocalDate from, LocalDate to, Granularity granularity)
            throws SQLException {
        validateRange(from, to, granularity);
        LocalDate firstBucket = bucketStart(from, granularity);
        LocalDate lastBucket = bucketStart(to, granularity);
        return paymentDAO.listBills(null, null, false).stream()
                .filter(bill -> bill.dueDate() != null)
                .filter(bill -> {
                    LocalDate billBucket = bucketStart(bill.dueDate(), granularity);
                    return !billBucket.isBefore(firstBucket) && !billBucket.isAfter(lastBucket);
                })
                .toList();
    }

    public List<PaymentDAO.BillSummary> debtsInRange(LocalDate from, LocalDate to, Granularity granularity)
            throws SQLException {
        return billsInRange(from, to, granularity).stream()
                .filter(bill -> bill.debtAmount() != null && bill.debtAmount().signum() > 0)
                .toList();
    }

    /** Formats the inclusive bucket range label matching revenue series labels. */
    public static String rangeSummary(LocalDate from, LocalDate to, Granularity granularity) {
        validateRange(from, to, granularity);
        String start = label(bucketStart(from, granularity), granularity);
        String end = label(bucketStart(to, granularity), granularity);
        return start.equals(end) ? start : start + " → " + end;
    }

    public void exportExcel(Path output, LocalDate from, LocalDate to, Granularity granularity)
            throws SQLException, IOException {
        validateRange(from, to, granularity);
        List<RevenuePoint> revenue = revenue(from, to, granularity);
        List<PaymentReceipt> receipts = paymentDAO.listReceipts(from, to);
        List<PaymentDAO.BillSummary> debtSnapshot = debts(null, null);
        ExcelExporter.export(output, from, to, granularity, revenue, receipts, debtSnapshot);
    }

    private static void validateRange(LocalDate from, LocalDate to, Granularity granularity) {
        if (from == null || to == null || granularity == null) {
            throw new IllegalArgumentException("from, to, and granularity are required");
        }
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("from must not be after to");
        }
    }

    private static LocalDate bucketStart(LocalDate date, Granularity granularity) {
        return switch (granularity) {
            case MONTH -> date.withDayOfMonth(1);
            case QUARTER -> date.withMonth(((date.getMonthValue() - 1) / 3) * 3 + 1).withDayOfMonth(1);
            case YEAR -> date.withDayOfYear(1);
        };
    }

    private static LocalDate nextBucket(LocalDate date, Granularity granularity) {
        return switch (granularity) {
            case MONTH -> date.plusMonths(1);
            case QUARTER -> date.plusMonths(3);
            case YEAR -> date.plusYears(1);
        };
    }

    private static String label(LocalDate bucket, Granularity granularity) {
        return switch (granularity) {
            case MONTH -> String.format("%04d-%02d", bucket.getYear(), bucket.getMonthValue());
            case QUARTER -> String.format("%04d-Q%d", bucket.getYear(), ((bucket.getMonthValue() - 1) / 3) + 1);
            case YEAR -> Integer.toString(bucket.getYear());
        };
    }
}
