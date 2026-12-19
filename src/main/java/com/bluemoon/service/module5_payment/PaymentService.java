package com.bluemoon.service.module5_payment;

import com.bluemoon.dao.module5_payment.PaymentDAO;
import com.bluemoon.model.module5_payment.PaymentReceipt;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Business rules for recording payments and reading payment data. */
public class PaymentService {
    private static final BigDecimal MAX_NUMERIC_15_2 = new BigDecimal("9999999999999.99");
    private static final int MAX_NOTES_LENGTH = 1000;

    public static final List<String> PAYMENT_METHODS = List.of(
            "Tiền mặt", "Chuyển khoản", "Thẻ ngân hàng", "Ví điện tử");

    private final PaymentDAO paymentDAO;
    private final Clock clock;

    public PaymentService() {
        this(new PaymentDAO(), Clock.systemDefaultZone());
    }

    public PaymentService(PaymentDAO paymentDAO) {
        this(paymentDAO, Clock.systemDefaultZone());
    }

    public PaymentService(PaymentDAO paymentDAO, Clock clock) {
        this.paymentDAO = Objects.requireNonNull(paymentDAO, "paymentDAO");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public static String newReceiptCode() {
        return "BL-" + UUID.randomUUID();
    }

    public PaymentReceipt recordPayment(int billId, int collectorId, BigDecimal amount,
                                        String method, LocalDate date, String notes,
                                        String receiptCode) throws java.sql.SQLException {
        if (billId <= 0 || collectorId <= 0) {
            throw new IllegalArgumentException("billId and collectorId must be positive");
        }
        BigDecimal normalizedAmount = validateAmount(amount);
        if (!PAYMENT_METHODS.contains(method)) {
            throw new IllegalArgumentException("Unsupported payment method");
        }
        if (date == null || date.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("Payment date cannot be null or in the future");
        }
        if (notes != null && notes.length() > MAX_NOTES_LENGTH) {
            throw new IllegalArgumentException("notes must not exceed " + MAX_NOTES_LENGTH + " characters");
        }
        if (receiptCode == null || receiptCode.isBlank() || receiptCode.length() > 50) {
            throw new IllegalArgumentException("receipt code must contain 1-50 non-blank characters");
        }

        PaymentReceipt request = new PaymentReceipt(
                0, receiptCode, billId, collectorId, normalizedAmount, method, date, notes, null, null);
        return paymentDAO.createReceipt(request);
    }

    public List<PaymentDAO.BillSummary> listBills(String keyword, Integer periodId, boolean debtOnly)
            throws java.sql.SQLException {
        return paymentDAO.listBills(keyword, periodId, debtOnly);
    }

    public List<PaymentDAO.FeePeriodOption> listPeriods() throws java.sql.SQLException {
        return paymentDAO.listPeriods();
    }

    public List<PaymentDAO.Collector> listCollectors() throws java.sql.SQLException {
        return paymentDAO.listCollectors();
    }

    public List<PaymentReceipt> listReceipts(int billId) throws java.sql.SQLException {
        return paymentDAO.listReceipts(billId);
    }

    public static BigDecimal calculateChange(BigDecimal tendered, BigDecimal debt) {
        validateTenderAndDebt(tendered, debt);
        return tendered.compareTo(debt) > 0 ? tendered.subtract(debt) : BigDecimal.ZERO;
    }

    public static BigDecimal paymentAmount(BigDecimal tendered, BigDecimal debt) {
        validateTenderAndDebt(tendered, debt);
        return tendered.min(debt);
    }

    private static BigDecimal validateAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.scale() > 2
                || amount.compareTo(MAX_NUMERIC_15_2) > 0) {
            throw new IllegalArgumentException("amount must be positive and fit NUMERIC(15,2)");
        }
        return amount.setScale(2);
    }

    private static void validateTenderAndDebt(BigDecimal tendered, BigDecimal debt) {
        if (tendered == null || debt == null || tendered.signum() <= 0 || debt.signum() <= 0
                || tendered.scale() > 2 || debt.scale() > 2) {
            throw new IllegalArgumentException("tendered and debt must be positive monetary values");
        }
    }
}
