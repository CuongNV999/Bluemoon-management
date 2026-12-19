package com.bluemoon.module5;

import com.bluemoon.dao.module5_payment.PaymentDAO;
import com.bluemoon.model.module5_payment.PaymentReceipt;
import com.bluemoon.service.module5_payment.PaymentService;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.*;
import java.sql.SQLException;
import static org.junit.jupiter.api.Assertions.*;

class PaymentServiceTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 9);
    private static final Clock CLOCK = Clock.fixed(TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC);
    private static class FakeDAO extends PaymentDAO {
        int calls;
        FakeDAO() { super(() -> { throw new SQLException("Không được kết nối DB trong unit test"); }); }
        @Override public PaymentReceipt createReceipt(PaymentReceipt receipt) {
            calls++;
            return receipt;
        }
    }
    private PaymentReceipt submit(PaymentService service, BigDecimal amount) throws SQLException {
        return service.recordPayment(6, 2, amount, "Tiền mặt", TODAY, "Đóng phí", "BL-unit-test");
    }
    @Test void acceptsExactPositiveAmount() throws Exception {
        FakeDAO dao = new FakeDAO();
        PaymentReceipt result = submit(new PaymentService(dao, CLOCK), new BigDecimal("1234567.89"));
        assertEquals(0, result.amountPaid().compareTo(new BigDecimal("1234567.89")));
        assertEquals(1, dao.calls);
    }
    @Test void rejectsNullAmount() { assertThrows(IllegalArgumentException.class, () -> submit(new PaymentService(new FakeDAO(), CLOCK), null)); }
    @Test void rejectsZero() { assertThrows(IllegalArgumentException.class, () -> submit(new PaymentService(new FakeDAO(), CLOCK), BigDecimal.ZERO)); }
    @Test void rejectsNegative() { assertThrows(IllegalArgumentException.class, () -> submit(new PaymentService(new FakeDAO(), CLOCK), new BigDecimal("-1"))); }
    @Test void rejectsFractionalCent() { assertThrows(IllegalArgumentException.class, () -> submit(new PaymentService(new FakeDAO(), CLOCK), new BigDecimal("1.001"))); }
    @Test void rejectsDatabaseOverflow() { assertThrows(IllegalArgumentException.class, () -> submit(new PaymentService(new FakeDAO(), CLOCK), new BigDecimal("10000000000000.00"))); }
    @Test void acceptsDatabaseMaximum() throws Exception { submit(new PaymentService(new FakeDAO(), CLOCK), new BigDecimal("9999999999999.99")); }
    @Test void rejectsFutureDate() {
        assertThrows(IllegalArgumentException.class, () -> new PaymentService(new FakeDAO(), CLOCK).recordPayment(6, 2, BigDecimal.TEN, "Tiền mặt", TODAY.plusDays(1), "", "BL-future"));
    }
    @Test void rejectsMissingDate() {
        assertThrows(IllegalArgumentException.class, () -> new PaymentService(new FakeDAO(), CLOCK).recordPayment(6, 2, BigDecimal.TEN, "Tiền mặt", null, "", "BL-date"));
    }
    @Test void rejectsUnsupportedMethod() {
        assertThrows(IllegalArgumentException.class, () -> new PaymentService(new FakeDAO(), CLOCK).recordPayment(6, 2, BigDecimal.TEN, "Bitcoin", TODAY, "", "BL-method"));
    }
    @Test void rejectsMissingBill() {
        assertThrows(IllegalArgumentException.class, () -> new PaymentService(new FakeDAO(), CLOCK).recordPayment(0, 2, BigDecimal.TEN, "Tiền mặt", TODAY, "", "BL-bill"));
    }
    @Test void rejectsMissingCollector() {
        assertThrows(IllegalArgumentException.class, () -> new PaymentService(new FakeDAO(), CLOCK).recordPayment(6, 0, BigDecimal.TEN, "Tiền mặt", TODAY, "", "BL-user"));
    }
    @Test void rejectsBlankRequestCode() {
        assertThrows(IllegalArgumentException.class, () -> new PaymentService(new FakeDAO(), CLOCK).recordPayment(6, 2, BigDecimal.TEN, "Tiền mặt", TODAY, "", " "));
    }
    @Test void generatedCodesAreDistinctAndFitSchema() {
        String a = PaymentService.newReceiptCode(), b = PaymentService.newReceiptCode();
        assertNotEquals(a, b); assertTrue(a.length() <= 50); assertTrue(a.startsWith("BL-"));
    }
    @Test void cashChangeIsExact() {
        assertEquals(0, PaymentService.calculateChange(new BigDecimal("2000000"), new BigDecimal("1555000")).compareTo(new BigDecimal("445000")));
        assertEquals(0, PaymentService.paymentAmount(new BigDecimal("2000000"), new BigDecimal("1555000")).compareTo(new BigDecimal("1555000")));
    }
    @Test void partialCashHasNoChange() {
        assertEquals(0, PaymentService.calculateChange(new BigDecimal("500000"), new BigDecimal("1555000")).compareTo(BigDecimal.ZERO));
        assertEquals(0, PaymentService.paymentAmount(new BigDecimal("500000"), new BigDecimal("1555000")).compareTo(new BigDecimal("500000")));
    }
}
