package com.bluemoon.dao.module5_payment;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module5_payment.PaymentReceipt;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** JDBC data access for payment receipts, bills, and payment statistics. */
public class PaymentDAO {
    private static final BigDecimal MAX_NUMERIC_15_2 = new BigDecimal("9999999999999.99");

    @FunctionalInterface
    public interface ConnectionProvider {
        Connection getConnection() throws SQLException;
    }

    public record BillSummary(
            int billId,
            String roomNumber,
            String periodName,
            LocalDate dueDate,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal debtAmount,
            String paymentStatus) {
    }

    public record FeePeriodOption(int id, String name) {
    }

    public record Collector(int userId, String fullName, String role) {
    }

    public record RevenueRow(LocalDate date, BigDecimal amount) {
    }

    @FunctionalInterface
    private interface SqlWork<T> {
        T run(Connection connection) throws SQLException;
    }

    private final ConnectionProvider connectionProvider;
    private final boolean sharedConnection;

    public PaymentDAO() {
        this(() -> DatabaseConnection.getInstance().getConnection(), true);
    }

    public PaymentDAO(ConnectionProvider connectionProvider) {
        this(connectionProvider, false);
    }

    private PaymentDAO(ConnectionProvider connectionProvider, boolean sharedConnection) {
        this.connectionProvider = Objects.requireNonNull(connectionProvider, "connectionProvider");
        this.sharedConnection = sharedConnection;
    }

    public List<BillSummary> listBills(String keyword, Integer periodId, boolean debtOnly) throws SQLException {
        return execute(connection -> {
            StringBuilder sql = new StringBuilder("""
                    SELECT b.bill_id, a.room_number, fp.period_name, fp.due_date,
                           b.total_amount, b.paid_amount, b.debt_amount, b.payment_status
                    FROM bills b
                    JOIN apartments a ON a.apartment_id = b.apartment_id
                    JOIN fee_periods fp ON fp.fee_period_id = b.fee_period_id
                    WHERE (? = '' OR LOWER(a.room_number) LIKE LOWER(?) ESCAPE '\\')
                    """);
            if (periodId != null) {
                sql.append(" AND b.fee_period_id = ?");
            }
            if (debtOnly) {
                sql.append(" AND b.debt_amount > 0");
            }
            sql.append(" ORDER BY fp.year, fp.month, a.room_number, b.bill_id");
            try (PreparedStatement statement = connection.prepareStatement(sql.toString())) {
                String search = keyword == null ? "" : "%" + escapeLike(keyword) + "%";
                statement.setString(1, keyword == null || keyword.isEmpty() ? "" : keyword);
                statement.setString(2, search);
                if (periodId == null) {
                    // No period predicate is needed when no period was selected.
                } else {
                    statement.setInt(3, periodId);
                }
                try (ResultSet results = statement.executeQuery()) {
                    List<BillSummary> bills = new ArrayList<>();
                    while (results.next()) {
                        bills.add(new BillSummary(
                                results.getInt("bill_id"),
                                results.getString("room_number"),
                                results.getString("period_name"),
                                results.getDate("due_date").toLocalDate(),
                                results.getBigDecimal("total_amount"),
                                results.getBigDecimal("paid_amount"),
                                results.getBigDecimal("debt_amount"),
                                results.getString("payment_status")));
                    }
                    return bills;
                }
            }
        });
    }

    public List<FeePeriodOption> listPeriods() throws SQLException {
        return execute(connection -> {
            String sql = """
                    SELECT fee_period_id, period_name
                    FROM fee_periods
                    ORDER BY year DESC, month DESC, fee_period_id DESC
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql);
                 ResultSet results = statement.executeQuery()) {
                List<FeePeriodOption> periods = new ArrayList<>();
                while (results.next()) {
                    periods.add(new FeePeriodOption(results.getInt(1), results.getString(2)));
                }
                return periods;
            }
        });
    }

    public List<Collector> listCollectors() throws SQLException {
        return execute(connection -> {
            String sql = """
                    SELECT user_id, full_name, role
                    FROM users
                    WHERE status = 'ACTIVE' AND role IN ('ADMIN', 'ACCOUNTANT')
                    ORDER BY full_name, user_id
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql);
                 ResultSet results = statement.executeQuery()) {
                List<Collector> collectors = new ArrayList<>();
                while (results.next()) {
                    collectors.add(new Collector(results.getInt(1), results.getString(2), results.getString(3)));
                }
                return collectors;
            }
        });
    }

    public List<PaymentReceipt> listReceipts(int billId) throws SQLException {
        if (billId <= 0) {
            throw new IllegalArgumentException("billId must be positive");
        }
        return execute(connection -> {
            String sql = receiptSelect() + " WHERE pr.bill_id = ? ORDER BY pr.payment_date, pr.receipt_id";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, billId);
                return readReceipts(statement);
            }
        });
    }

    public List<PaymentReceipt> listReceipts(LocalDate from, LocalDate to) throws SQLException {
        validateRange(from, to);
        return execute(connection -> {
            StringBuilder sql = new StringBuilder(receiptSelect()).append(" WHERE 1 = 1");
            if (from != null) {
                sql.append(" AND pr.payment_date >= ?");
            }
            if (to != null) {
                sql.append(" AND pr.payment_date <= ?");
            }
            sql.append(" ORDER BY pr.payment_date, pr.receipt_id");
            try (PreparedStatement statement = connection.prepareStatement(sql.toString())) {
                int parameter = 1;
                if (from != null) {
                    statement.setDate(parameter++, Date.valueOf(from));
                }
                if (to != null) {
                    statement.setDate(parameter, Date.valueOf(to));
                }
                return readReceipts(statement);
            }
        });
    }

    public List<RevenueRow> revenueByDate(LocalDate from, LocalDate to) throws SQLException {
        validateRange(from, to);
        return execute(connection -> {
            String sql = """
                    SELECT payment_date, SUM(amount_paid) AS amount
                    FROM payment_receipts
                    WHERE payment_date >= ? AND payment_date <= ?
                    GROUP BY payment_date
                    ORDER BY payment_date
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setDate(1, Date.valueOf(from));
                statement.setDate(2, Date.valueOf(to));
                try (ResultSet results = statement.executeQuery()) {
                    List<RevenueRow> rows = new ArrayList<>();
                    while (results.next()) {
                        rows.add(new RevenueRow(results.getDate("payment_date").toLocalDate(),
                                results.getBigDecimal("amount")));
                    }
                    return rows;
                }
            }
        });
    }

    /**
     * Creates a receipt and updates its bill in one transaction. A PostgreSQL
     * transaction advisory lock serializes retries that use the same receipt code;
     * the bill row lock serializes different payments for one bill.
     */
    public PaymentReceipt createReceipt(PaymentReceipt receipt) throws SQLException {
        validateReceiptInput(receipt);
        return execute(connection -> createReceiptTransaction(connection, receipt));
    }

    private PaymentReceipt createReceiptTransaction(Connection connection, PaymentReceipt requested)
            throws SQLException {
        boolean originalAutoCommit = connection.getAutoCommit();
        boolean transactionStarted = false;
        try {
            connection.setAutoCommit(false);
            transactionStarted = true;

            lockReceiptCode(connection, requested.receiptCode());
            PaymentReceipt existing = findReceiptByCode(connection, requested.receiptCode());
            if (existing != null) {
                if (!sameRequest(existing, requested)) {
                    throw new IllegalStateException("Receipt code is already used for a different payment");
                }
                connection.commit();
                return existing;
            }

            BillState bill = lockBill(connection, requested.billId());
            if (bill == null) {
                throw new IllegalStateException("Bill does not exist");
            }
            if ("CLOSED".equals(bill.periodStatus())) {
                throw new IllegalStateException("The fee period is closed");
            }
            if ("PROCESSING".equals(bill.periodStatus())) {
                throw new IllegalStateException(
                        "Đợt thu phí đang ở trạng thái Đang xử lý (chờ chốt bảng kê). Hãy chuyển sang Đang mở (OPEN) trước khi thu tiền.");
            }
            if (requested.paymentDate().isBefore(bill.createdDate())) {
                throw new IllegalArgumentException("Payment date cannot precede bill creation date");
            }
            if (requested.amountPaid().compareTo(bill.debtAmount()) > 0
                    || bill.debtAmount().signum() <= 0) {
                throw new IllegalStateException("Payment exceeds the current bill debt");
            }

            Collector collector = findActiveCollector(connection, requested.collectorUserId());
            if (collector == null) {
                throw new IllegalStateException("Collector must be an active ADMIN or ACCOUNTANT");
            }

            int receiptId;
            String insertSql = """
                    INSERT INTO payment_receipts
                        (receipt_code, bill_id, collector_user_id, amount_paid, payment_method, payment_date, notes)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    RETURNING receipt_id
                    """;
            try (PreparedStatement statement = connection.prepareStatement(insertSql)) {
                statement.setString(1, requested.receiptCode());
                statement.setInt(2, requested.billId());
                statement.setInt(3, requested.collectorUserId());
                statement.setBigDecimal(4, requested.amountPaid());
                statement.setString(5, requested.paymentMethod());
                statement.setDate(6, Date.valueOf(requested.paymentDate()));
                statement.setString(7, requested.notes());
                try (ResultSet results = statement.executeQuery()) {
                    if (!results.next()) {
                        throw new SQLException("Receipt insert returned no receipt id");
                    }
                    receiptId = results.getInt(1);
                }
            }

            String updateSql = """
                    UPDATE bills
                    SET paid_amount = paid_amount + ?,
                        debt_amount = debt_amount - ?,
                        payment_status = CASE
                            WHEN debt_amount - ? = 0 THEN 'Đã nộp'
                            ELSE 'Còn nợ'
                        END
                    WHERE bill_id = ? AND debt_amount >= ?
                    """;
            try (PreparedStatement statement = connection.prepareStatement(updateSql)) {
                statement.setBigDecimal(1, requested.amountPaid());
                statement.setBigDecimal(2, requested.amountPaid());
                statement.setBigDecimal(3, requested.amountPaid());
                statement.setInt(4, requested.billId());
                statement.setBigDecimal(5, requested.amountPaid());
                if (statement.executeUpdate() != 1) {
                    throw new IllegalStateException("Bill debt changed before payment could be applied");
                }
            }

            PaymentReceipt stored = findReceiptById(connection, receiptId);
            if (stored == null) {
                throw new SQLException("Receipt disappeared before transaction commit");
            }
            connection.commit();
            return stored;
        } catch (SQLException | RuntimeException failure) {
            if (transactionStarted) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
            }
            throw failure;
        } finally {
            if (transactionStarted) {
                connection.setAutoCommit(originalAutoCommit);
            }
        }
    }

    private static void lockReceiptCode(Connection connection, String receiptCode) throws SQLException {
        String sql = "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, receiptCode);
            statement.executeQuery().close();
        }
    }

    private static BillState lockBill(Connection connection, int billId) throws SQLException {
        String sql = """
                SELECT b.debt_amount, b.created_at::date AS created_date, fp.status AS period_status
                FROM bills b
                JOIN fee_periods fp ON fp.fee_period_id = b.fee_period_id
                WHERE b.bill_id = ?
                FOR UPDATE OF b
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, billId);
            try (ResultSet results = statement.executeQuery()) {
                if (!results.next()) {
                    return null;
                }
                return new BillState(results.getBigDecimal("debt_amount"),
                        results.getDate("created_date").toLocalDate(),
                        results.getString("period_status"));
            }
        }
    }

    private static Collector findActiveCollector(Connection connection, int userId) throws SQLException {
        String sql = """
                SELECT user_id, full_name, role
                FROM users
                WHERE user_id = ? AND status = 'ACTIVE' AND role IN ('ADMIN', 'ACCOUNTANT')
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, userId);
            try (ResultSet results = statement.executeQuery()) {
                if (!results.next()) {
                    return null;
                }
                return new Collector(results.getInt("user_id"), results.getString("full_name"),
                        results.getString("role"));
            }
        }
    }

    private static PaymentReceipt findReceiptByCode(Connection connection, String code) throws SQLException {
        String sql = receiptSelect() + " WHERE pr.receipt_code = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, code);
            try (ResultSet results = statement.executeQuery()) {
                return results.next() ? readReceipt(results) : null;
            }
        }
    }

    private static PaymentReceipt findReceiptById(Connection connection, int receiptId) throws SQLException {
        String sql = receiptSelect() + " WHERE pr.receipt_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, receiptId);
            try (ResultSet results = statement.executeQuery()) {
                return results.next() ? readReceipt(results) : null;
            }
        }
    }

    private static String receiptSelect() {
        return """
                SELECT pr.receipt_id, pr.receipt_code, pr.bill_id, pr.collector_user_id,
                       pr.amount_paid, pr.payment_method, pr.payment_date, pr.notes,
                       a.room_number, u.full_name AS collector_name
                FROM payment_receipts pr
                JOIN bills b ON b.bill_id = pr.bill_id
                JOIN apartments a ON a.apartment_id = b.apartment_id
                JOIN users u ON u.user_id = pr.collector_user_id
                """;
    }

    private static List<PaymentReceipt> readReceipts(PreparedStatement statement) throws SQLException {
        try (ResultSet results = statement.executeQuery()) {
            List<PaymentReceipt> receipts = new ArrayList<>();
            while (results.next()) {
                receipts.add(readReceipt(results));
            }
            return receipts;
        }
    }

    private static PaymentReceipt readReceipt(ResultSet results) throws SQLException {
        return new PaymentReceipt(
                results.getInt("receipt_id"),
                results.getString("receipt_code"),
                results.getInt("bill_id"),
                results.getInt("collector_user_id"),
                results.getBigDecimal("amount_paid"),
                results.getString("payment_method"),
                results.getDate("payment_date").toLocalDate(),
                results.getString("notes"),
                results.getString("room_number"),
                results.getString("collector_name"));
    }

    private static boolean sameRequest(PaymentReceipt stored, PaymentReceipt requested) {
        return Objects.equals(stored.receiptCode(), requested.receiptCode())
                && stored.billId() == requested.billId()
                && stored.collectorUserId() == requested.collectorUserId()
                && stored.amountPaid().compareTo(requested.amountPaid()) == 0
                && Objects.equals(stored.paymentMethod(), requested.paymentMethod())
                && Objects.equals(stored.paymentDate(), requested.paymentDate())
                && Objects.equals(stored.notes(), requested.notes());
    }

    private static void validateReceiptInput(PaymentReceipt receipt) {
        if (receipt == null) {
            throw new IllegalArgumentException("receipt is required");
        }
        if (receipt.receiptCode() == null || receipt.receiptCode().isBlank()
                || receipt.receiptCode().length() > 50) {
            throw new IllegalArgumentException("receipt code must contain 1-50 non-blank characters");
        }
        if (receipt.billId() <= 0 || receipt.collectorUserId() <= 0) {
            throw new IllegalArgumentException("bill and collector ids must be positive");
        }
        if (receipt.amountPaid() == null || receipt.amountPaid().signum() <= 0
                || receipt.amountPaid().scale() > 2
                || receipt.amountPaid().compareTo(MAX_NUMERIC_15_2) > 0) {
            throw new IllegalArgumentException("amount must be positive and fit NUMERIC(15,2)");
        }
        if (receipt.paymentMethod() == null || receipt.paymentDate() == null) {
            throw new IllegalArgumentException("payment method and date are required");
        }
        if (receipt.notes() != null && receipt.notes().length() > 1000) {
            throw new IllegalArgumentException("notes must not exceed 1000 characters");
        }
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("from must not be after to");
        }
    }

    private static void setNullableDate(PreparedStatement statement, int index, LocalDate date) throws SQLException {
        if (date == null) {
            statement.setNull(index, Types.DATE);
        } else {
            statement.setDate(index, Date.valueOf(date));
        }
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static <T> T executeWithConnection(ConnectionProvider provider, boolean close,
                                                 SqlWork<T> work) throws SQLException {
        if (!close) {
            return work.run(provider.getConnection());
        }
        try (Connection connection = provider.getConnection()) {
            return work.run(connection);
        }
    }

    private <T> T execute(SqlWork<T> work) throws SQLException {
        if (sharedConnection) {
            synchronized (DatabaseConnection.class) {
                return executeWithConnection(connectionProvider, false, work);
            }
        }
        return executeWithConnection(connectionProvider, true, work);
    }

    private record BillState(BigDecimal debtAmount, LocalDate createdDate, String periodStatus) {
    }
}
