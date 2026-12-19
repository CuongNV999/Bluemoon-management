package com.bluemoon.module5;

import com.bluemoon.dao.module5_payment.PaymentDAO;
import com.bluemoon.model.module5_payment.PaymentReceipt;
import com.bluemoon.service.module5_payment.PaymentService;
import com.bluemoon.service.module5_payment.StatisticService;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.*;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class PaymentIntegrationTest {
    private String url, user, password, schema;
    private PaymentDAO dao;
    private PaymentService service;
    private static final LocalDate TODAY = LocalDate.of(2026,11,9);
    @BeforeEach void prepareIsolatedSchema() throws Exception {
        url = System.getenv("MODULE5_TEST_DB_URL");
        Assumptions.assumeTrue(url != null && !url.isBlank(), "Cần MODULE5_TEST_DB_URL để chạy PostgreSQL integration test");
        user = System.getenv().getOrDefault("MODULE5_TEST_DB_USER", "bluemoon_test");
        password = System.getenv().getOrDefault("MODULE5_TEST_DB_PASSWORD", "");
        schema = "datlk_test_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection c = DriverManager.getConnection(url,user,password); Statement s = c.createStatement()) {
            s.execute("CREATE SCHEMA " + schema);
            s.execute("SET search_path TO " + schema);
            try (var in = getClass().getResourceAsStream("/sql/init_schema.sql")) {
                assertNotNull(in); s.execute(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        dao = new PaymentDAO(this::connect);
        service = new PaymentService(dao, Clock.fixed(TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(),ZoneOffset.UTC));
    }
    private Connection connect() throws SQLException {
        Connection c = DriverManager.getConnection(url,user,password);
        try (Statement s = c.createStatement()) { s.execute("SET search_path TO " + schema); }
        return c;
    }
    @AfterEach void cleanIsolatedSchema() throws SQLException {
        if (schema != null) try (Connection c = DriverManager.getConnection(url,user,password); Statement s = c.createStatement()) { s.execute("DROP SCHEMA " + schema + " CASCADE"); }
    }
    private PaymentReceipt pay(int bill,int collector,String amount,String code) throws SQLException {
        return service.recordPayment(bill,collector,new BigDecimal(amount),"Tiền mặt",TODAY,"Kiểm thử DATLK",code);
    }
    private PaymentDAO.BillSummary bill(int id) throws SQLException { return dao.listBills("",null,false).stream().filter(x -> x.billId()==id).findFirst().orElseThrow(); }
    @Test void partialPaymentUpdatesReceiptAndDebtAtomically() throws Exception {
        PaymentReceipt r = pay(6,2,"500000","BL-partial");
        assertTrue(r.receiptId()>0); assertEquals("P103",r.roomNumber());
        assertEquals("Còn nợ",bill(6).paymentStatus());
        assertEquals(0,bill(6).paidAmount().compareTo(new BigDecimal("500000")));
        assertEquals(0,bill(6).debtAmount().compareTo(new BigDecimal("1055000")));
        assertEquals(1,dao.listReceipts(6).size());
    }
    @Test void fullPaymentMarksBillPaid() throws Exception {
        pay(6,2,"1555000","BL-full"); assertEquals("Đã nộp",bill(6).paymentStatus()); assertEquals(0,bill(6).debtAmount().compareTo(BigDecimal.ZERO));
    }
    @Test void overpaymentDoesNotInsertOrChangeBill() throws Exception {
        assertThrows(Exception.class, () -> pay(6,2,"1555000.01","BL-over"));
        assertEquals(0,dao.listReceipts(6).size()); assertEquals(0,bill(6).paidAmount().compareTo(BigDecimal.ZERO));
    }
    @Test void transferOverpaymentIsRejected() throws Exception {
        assertThrows(Exception.class, () -> service.recordPayment(6,2,new BigDecimal("1555000.01"),"Chuyển khoản",TODAY,"","BL-transfer-over"));
        assertEquals(0,dao.listReceipts(6).size()); assertEquals(0,bill(6).paidAmount().compareTo(BigDecimal.ZERO));
    }
    @Test void alreadyPaidBillRejectsMoreMoney() throws Exception { assertThrows(Exception.class,() -> pay(4,2,"1","BL-again")); assertEquals(1,dao.listReceipts(4).size()); }
    @Test void managerCannotCollect() { assertThrows(Exception.class,() -> pay(6,3,"1","BL-manager")); }
    @Test void unknownCollectorCannotCollect() { assertThrows(Exception.class,() -> pay(6,9999,"1","BL-unknown")); }
    @Test void lockedAccountCannotCollect() throws Exception {
        try(Connection c=connect(); PreparedStatement s=c.prepareStatement("UPDATE users SET status='LOCKED' WHERE user_id=?")) { s.setInt(1,2); s.executeUpdate(); }
        assertThrows(Exception.class,() -> pay(6,2,"1","BL-locked")); assertEquals(0,dao.listReceipts(6).size());
    }
    @Test void closedPeriodIsRejected() throws Exception {
        try(Connection c=connect(); PreparedStatement s=c.prepareStatement("UPDATE fee_periods SET status='CLOSED' WHERE fee_period_id=?")) { s.setInt(1,2); s.executeUpdate(); }
        assertThrows(Exception.class,() -> pay(6,2,"1","BL-closed"));
    }
    @Test void sameRequestIsIdempotent() throws Exception {
        var first=pay(6,2,"500000","BL-repeat"); var second=pay(6,2,"500000","BL-repeat");
        assertEquals(first.receiptId(),second.receiptId()); assertEquals(1,dao.listReceipts(6).size()); assertEquals(0,bill(6).paidAmount().compareTo(new BigDecimal("500000")));
    }
    @Test void reusedCodeWithDifferentPayloadIsRejected() throws Exception {
        pay(6,2,"500000","BL-mismatch"); assertThrows(Exception.class,() -> pay(6,2,"400000","BL-mismatch")); assertEquals(1,dao.listReceipts(6).size());
    }
    @Test void backdateBeforeBillCreationIsRejected() {
        assertThrows(Exception.class,() -> service.recordPayment(6,2,BigDecimal.TEN,"Tiền mặt",LocalDate.of(2026,9,30),"","BL-backdate"));
    }
    @Test void failedBillUpdateRollsBackReceiptInsertion() throws Exception {
        try(Connection c=connect(); Statement s=c.createStatement()) {
            s.execute("CREATE FUNCTION refuse_bill_update() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'injected failure'; END $$");
            s.execute("CREATE TRIGGER fail_update BEFORE UPDATE ON bills FOR EACH ROW EXECUTE FUNCTION refuse_bill_update()");
        }
        assertThrows(Exception.class,() -> pay(6,2,"100000","BL-rollback"));
        assertEquals(0,dao.listReceipts(6).size()); assertEquals(0,bill(6).paidAmount().compareTo(BigDecimal.ZERO));
    }
    @Test void keywordIsLiteralAndPeriodFilterWorks() throws Exception {
        assertEquals(0,dao.listBills("' OR 1=1 --",null,false).size());
        assertEquals(10,dao.listBills("",2,false).size());
        assertEquals(1,dao.listBills("P103",2,true).size());
    }
    @Test void revenueUsesReceiptDatesAndDebtUsesCurrentBalance() throws Exception {
        var stats=new StatisticService(dao);
        var rows=stats.revenue(LocalDate.of(2026,10,1),LocalDate.of(2026,10,31),StatisticService.Granularity.MONTH);
        assertEquals(0,rows.get(0).amount().compareTo(new BigDecimal("15163500")));
        assertEquals(6,stats.debts("",2).size());
        pay(6,2,"500000","BL-stat");
        assertEquals(0,stats.revenue(LocalDate.of(2026,11,1),TODAY,StatisticService.Granularity.MONTH).get(0).amount().compareTo(new BigDecimal("500000")));
    }
    @Test void concurrentOverlappingPaymentsCannotOverpay() throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(2); CountDownLatch start=new CountDownLatch(1);
        try {
            Callable<Boolean> a=() -> { start.await(); try { pay(6,2,"1000000","BL-race-A"); return true; } catch(Exception e) { return false; } };
            Callable<Boolean> b=() -> { start.await(); try { pay(6,4,"1000000","BL-race-B"); return true; } catch(Exception e) { return false; } };
            var fa=pool.submit(a); var fb=pool.submit(b); start.countDown();
            int successful=(fa.get(15,TimeUnit.SECONDS)?1:0)+(fb.get(15,TimeUnit.SECONDS)?1:0);
            assertEquals(1,successful); assertEquals(1,dao.listReceipts(6).size()); assertEquals(0,bill(6).paidAmount().compareTo(new BigDecimal("1000000")));
        } finally { pool.shutdownNow(); }
    }
    @Test void concurrentSameRequestCreatesExactlyOneReceipt() throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(2); CountDownLatch start=new CountDownLatch(1);
        try {
            Callable<PaymentReceipt> work=() -> { start.await(); return pay(6,2,"500000","BL-concurrent-repeat"); };
            var a=pool.submit(work); var b=pool.submit(work); start.countDown();
            assertEquals(a.get(15,TimeUnit.SECONDS).receiptId(),b.get(15,TimeUnit.SECONDS).receiptId()); assertEquals(1,dao.listReceipts(6).size());
        } finally { pool.shutdownNow(); }
    }
    @Test void adminCanCollect() throws Exception { assertTrue(pay(6,1,"1","BL-admin").receiptId()>0); }
    @Test void remainingPartialBillCanBeSettled() throws Exception {
        pay(7,2,"1770000","BL-settle"); assertEquals("Đã nộp",bill(7).paymentStatus());
        assertEquals(0,bill(7).paidAmount().compareTo(new BigDecimal("3770000")));
    }
    @Test void unknownBillIsRejected() { assertThrows(Exception.class,() -> pay(99999,2,"1","BL-no-bill")); }
    @Test void failedReceiptInsertLeavesBillUnchanged() throws Exception {
        try(Connection c=connect(); Statement s=c.createStatement()) {
            s.execute("CREATE FUNCTION refuse_receipt_insert() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'injected insert failure'; END $$");
            s.execute("CREATE TRIGGER fail_insert BEFORE INSERT ON payment_receipts FOR EACH ROW EXECUTE FUNCTION refuse_receipt_insert()");
        }
        assertThrows(Exception.class,() -> pay(6,2,"1","BL-insert-fail"));
        assertEquals(0,dao.listReceipts(6).size()); assertEquals(0,bill(6).paidAmount().compareTo(BigDecimal.ZERO));
    }
    @Test void unsupportedMethodAtDAOIsRejectedAndRolledBack() throws Exception {
        assertThrows(Exception.class,() -> dao.createReceipt(new PaymentReceipt(0,"BL-bad-method",6,2,BigDecimal.ONE,"Crypto",TODAY,"","","")));
        assertEquals(0,dao.listReceipts(6).size()); assertEquals(0,bill(6).paidAmount().compareTo(BigDecimal.ZERO));
    }
    @Test void historicalValidPaymentUsesPaymentDate() throws Exception {
        service.recordPayment(6,2,BigDecimal.ONE,"Tiền mặt",LocalDate.of(2026,10,31),"","BL-history");
        assertEquals(0,new StatisticService(dao).revenue(LocalDate.of(2026,10,31),LocalDate.of(2026,10,31),StatisticService.Granularity.MONTH).get(0).amount().compareTo(BigDecimal.ONE));
    }
    @Test void databaseMaximumIsStoredExactly() throws Exception {
        BigDecimal maximum=new BigDecimal("9999999999999.99");
        try(Connection c=connect(); PreparedStatement s=c.prepareStatement("UPDATE bills SET total_amount=?,debt_amount=? WHERE bill_id=?")) {
            s.setBigDecimal(1,maximum);s.setBigDecimal(2,maximum);s.setInt(3,6);s.executeUpdate();
        }
        var r=pay(6,2,maximum.toPlainString(),"BL-db-max");
        assertEquals(0,r.amountPaid().compareTo(maximum));assertEquals(0,bill(6).paidAmount().compareTo(maximum));assertEquals("Đã nộp",bill(6).paymentStatus());
    }
}
