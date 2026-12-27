package com.bluemoon.webadmin;

import com.bluemoon.dao.module4_fee.BillDAO;
import com.bluemoon.dao.module4_fee.BillDAO.BillRow;
import com.bluemoon.dao.module4_fee.FeeDAO;
import com.bluemoon.dao.module5_payment.PaymentDAO;
import com.bluemoon.dao.module6_operations.AuditLogDAO;
import com.bluemoon.dao.module6_operations.OperationsDAO;
import com.bluemoon.dao.module6_operations.ResidentAccountDAO;
import com.bluemoon.model.module1_auth.User;
import com.bluemoon.model.module4_fee.FeePeriod;
import com.bluemoon.model.module4_fee.FeeType;
import com.bluemoon.model.module5_payment.PaymentReceipt;
import com.bluemoon.model.module6_operations.OperationsModels.*;
import com.bluemoon.portal.PortalServer;
import com.bluemoon.service.module4_fee.FeeCalculationService;
import com.bluemoon.service.module5_payment.PaymentService;
import com.bluemoon.service.module5_payment.StatisticService;
import com.bluemoon.service.module5_payment.StatisticService.Granularity;
import com.bluemoon.service.module6_operations.SchemaMigrationService;
import com.bluemoon.util.DbConfigHelper;
import com.bluemoon.util.PasswordUtils;
import com.bluemoon.util.PaymentPdfExporter;
import com.bluemoon.util.PermissionUtils;
import com.bluemoon.util.PermissionUtils.Feature;
import com.bluemoon.util.QrCodeGenerator;
import com.bluemoon.util.SensitiveDataUtils;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Embedded HTTP Web Server serving the Stitch HTML/Tailwind Admin UI
 * backed directly by BlueMoon's PostgreSQL database and Java services.
 */
public final class AdminWebServer {

    private static final AdminWebServer INSTANCE = new AdminWebServer();
    private static final String COOKIE_NAME = "BM_ADMIN_TOKEN";
    private static final String BANK_BIN = "970436";
    private static final String BANK_NAME = "Vietcombank - CN Hà Nội";
    private static final String ACCOUNT_NO = "1026889999";
    private static final String ACCOUNT_NAME = "BQL CHUNG CU BLUE MOON";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final SecureRandom RANDOM = new SecureRandom();

    private HttpServer server;
    private ExecutorService executor;
    private int boundPort = 8082;

    private final Map<String, User> sessions = new ConcurrentHashMap<>();
    private final Map<String, User> ssoTokens = new ConcurrentHashMap<>();
    private final Set<String> unlockedIdCardTokens = ConcurrentHashMap.newKeySet();

    private final OperationsDAO operationsDAO = new OperationsDAO();
    private final AuditLogDAO auditLogDAO = new AuditLogDAO();
    private final ResidentAccountDAO residentAccountDAO = new ResidentAccountDAO();
    private final FeeDAO feeDAO = new FeeDAO();
    private final BillDAO billDAO = new BillDAO();
    private final FeeCalculationService feeCalculationService = new FeeCalculationService();
    private final PaymentDAO paymentDAO = new PaymentDAO(DbConfigHelper::openConnection);
    private final PaymentService paymentService = new PaymentService(paymentDAO);
    private final StatisticService statisticService = new StatisticService(paymentDAO);

    private AdminWebServer() {
    }

    public static AdminWebServer getInstance() {
        return INSTANCE;
    }

    public synchronized boolean isRunning() {
        return server != null;
    }

    public synchronized int getPort() {
        return boundPort;
    }

    public synchronized String getBaseUrl() {
        return "http://localhost:" + boundPort;
    }

    /** Issues a short-lived one-time SSO token so the logged-in desktop user opens Web Admin seamlessly. */
    public String issueSsoToken(User user) {
        if (user == null) {
            return null;
        }
        String token = generateToken();
        ssoTokens.put(token, user);
        return token;
    }

    public synchronized void start(int port) throws IOException, SQLException {
        if (server != null) {
            return;
        }
        try (Connection conn = DbConfigHelper.openConnection()) {
            SchemaMigrationService.ensureExtendedSchema(conn);
        }
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        boundPort = server.getAddress().getPort();
        executor = Executors.newFixedThreadPool(4);
        server.setExecutor(executor);

        server.createContext("/", this::handleRoot);
        server.createContext("/api/admin/auth/login", this::handleLogin);
        server.createContext("/api/admin/auth/sso", this::handleSso);
        server.createContext("/api/admin/auth/logout", this::handleLogout);
        server.createContext("/api/admin/auth/me", this::handleMe);
        server.createContext("/api/admin/portal/toggle", this::handlePortalToggle);
        server.createContext("/api/admin/command-center", this::handleCommandCenter);
        server.createContext("/api/admin/vietqr", this::handleVietQr);
        server.createContext("/api/admin/notice-pdf", this::handleNoticePdf);
        server.createContext("/api/admin/bills", this::handleBills);
        server.createContext("/api/admin/receipts", this::handleReceipts);
        server.createContext("/api/admin/receipt-pdf", this::handleReceiptPdf);
        server.createContext("/api/admin/payments", this::handleRecordPayment);
        server.createContext("/api/admin/statistics", this::handleStatistics);
        server.createContext("/api/admin/apartments", this::handleApartments);
        server.createContext("/api/admin/households/members", this::handleHouseholdMembers);
        server.createContext("/api/admin/households/history", this::handleHouseholdHistory);
        server.createContext("/api/admin/households", this::handleHouseholds);
        server.createContext("/api/admin/residents/idcard-visibility", this::handleIdCardVisibility);
        server.createContext("/api/admin/residents/export", this::handleResidentsExport);
        server.createContext("/api/admin/residents", this::handleResidents);
        server.createContext("/api/admin/demographics", this::handleDemographics);
        server.createContext("/api/admin/fee-types", this::handleFeeTypes);
        server.createContext("/api/admin/fee-periods/status", this::handleFeePeriodStatus);
        server.createContext("/api/admin/fee-periods", this::handleFeePeriods);
        server.createContext("/api/admin/billing-list/generate", this::handleBillingGenerate);
        server.createContext("/api/admin/billing-list/export", this::handleBillingExport);
        server.createContext("/api/admin/billing-list", this::handleBillingList);
        server.createContext("/api/admin/operations/feedback", this::handleOperationFeedback);
        server.createContext("/api/admin/operations/booking", this::handleOperationBooking);
        server.createContext("/api/admin/operations/maintenance", this::handleOperationMaintenance);
        server.createContext("/api/admin/operations/announcement", this::handleOperationAnnouncement);
        server.createContext("/api/admin/operations/resident-account", this::handleOperationResidentAccount);
        server.createContext("/api/admin/operations", this::handleOperations);
        server.createContext("/api/admin/users", this::handleUsers);
        server.start();
    }

    public synchronized void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        sessions.clear();
        ssoTokens.clear();
        unlockedIdCardTokens.clear();
    }

    private void handleRoot(HttpExchange ex) throws IOException {
        if (!"/".equals(ex.getRequestURI().getPath())) {
            sendJson(ex, 404, "{\"error\":\"Endpoint không tồn tại\"}");
            return;
        }
        try (InputStream in = AdminWebServer.class.getResourceAsStream("/webadmin/index.html")) {
            if (in == null) {
                sendText(ex, 404, "text/plain; charset=UTF-8", "WebAdmin HTML not found");
                return;
            }
            byte[] bytes = in.readAllBytes();
            ex.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            ex.getResponseHeaders().set("Cache-Control", "no-store, no-cache, must-revalidate");
            ex.sendResponseHeaders(200, bytes.length);
            ex.getResponseBody().write(bytes);
            ex.close();
        }
    }

    private void handleLogin(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        try (Connection conn = DbConfigHelper.openConnection()) {
            Map<String, String> body = parseFlatJson(readBody(ex));
            String username = body.getOrDefault("username", "").trim();
            String password = body.getOrDefault("password", "");
            Optional<User> opt = findUserByUsername(conn, username);
            if (opt.isEmpty() || !PasswordUtils.verifyPassword(password, opt.get().getPasswordHash())) {
                sendJson(ex, 401, "{\"error\":\"Sai tên đăng nhập hoặc mật khẩu.\"}");
                return;
            }
            User user = opt.get();
            if (!User.STATUS_ACTIVE.equals(user.getStatus())) {
                sendJson(ex, 403, "{\"error\":\"Tài khoản đang bị khóa.\"}");
                return;
            }
            String token = generateToken();
            sessions.put(token, user);
            ex.getResponseHeaders().add("Set-Cookie",
                    COOKIE_NAME + "=" + token + "; Path=/; HttpOnly; SameSite=Lax");
            sendJson(ex, 200, "{\"token\":\"" + esc(token) + "\",\"user\":" + userJson(user)
                    + ",\"portalRunning\":" + PortalServer.getInstance().isRunning() + "}");
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleSso(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        Map<String, String> body = parseFlatJson(readBody(ex));
        String sso = body.getOrDefault("sso", "").trim();
        User user = sso.isEmpty() ? null : ssoTokens.remove(sso);
        if (user == null) {
            sendJson(ex, 401, "{\"error\":\"SSO token không hợp lệ hoặc đã hết hạn.\"}");
            return;
        }
        String token = generateToken();
        sessions.put(token, user);
        ex.getResponseHeaders().add("Set-Cookie",
                COOKIE_NAME + "=" + token + "; Path=/; HttpOnly; SameSite=Lax");
        sendJson(ex, 200, "{\"token\":\"" + esc(token) + "\",\"user\":" + userJson(user)
                + ",\"portalRunning\":" + PortalServer.getInstance().isRunning() + "}");
    }

    private void handleLogout(HttpExchange ex) throws IOException {
        String token = extractToken(ex);
        if (token != null) {
            sessions.remove(token);
            unlockedIdCardTokens.remove(token);
        }
        ex.getResponseHeaders().add("Set-Cookie", COOKIE_NAME + "=; Path=/; Max-Age=0; HttpOnly");
        sendJson(ex, 200, "{\"ok\":true}");
    }

    private boolean isIdCardUnlocked(HttpExchange ex) {
        String token = extractToken(ex);
        return token != null && unlockedIdCardTokens.contains(token);
    }

    private String formatIdCardForResponse(HttpExchange ex, String rawIdCard) {
        if (rawIdCard == null || rawIdCard.isBlank()) {
            return "";
        }
        return isIdCardUnlocked(ex) ? rawIdCard.trim() : SensitiveDataUtils.maskIdCard(rawIdCard);
    }

    private void handleIdCardVisibility(HttpExchange ex) throws IOException {
        User u = requireAuth(ex);
        if (u == null) return;
        if (!PermissionUtils.canAccess(u, Feature.RESIDENT_MANAGEMENT)
                && !PermissionUtils.canAccess(u, Feature.HOUSEHOLD_MANAGEMENT)) {
            sendJson(ex, 403, "{\"error\":\"Bạn không có quyền truy cập chức năng này.\"}");
            return;
        }
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        String token = extractToken(ex);
        if (token == null) {
            sendJson(ex, 401, "{\"error\":\"Phiên đăng nhập không hợp lệ.\"}");
            return;
        }
        Map<String, String> body = parseFlatJson(readBody(ex));
        boolean show = "true".equalsIgnoreCase(body.getOrDefault("show", "false"));
        if (!show) {
            unlockedIdCardTokens.remove(token);
            sendJson(ex, 200, "{\"unlocked\":false}");
            return;
        }
        String password = body.getOrDefault("password", "");
        if (password.isEmpty()) {
            sendJson(ex, 400, "{\"error\":\"Vui lòng nhập mật khẩu xác thực.\"}");
            return;
        }
        try (Connection conn = DbConfigHelper.openConnection()) {
            Optional<User> dbUser = findUserByUsername(conn, u.getUsername());
            String hash = dbUser.map(User::getPasswordHash).orElse(u.getPasswordHash());
            if (hash == null || !PasswordUtils.verifyPassword(password, hash)) {
                sendJson(ex, 401, "{\"error\":\"Mật khẩu xác thực không đúng, không thể hiển thị CCCD.\"}");
                return;
            }
            unlockedIdCardTokens.add(token);
            AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "VIEW_ID_CARD", "SECURITY",
                    u.getUsername(), "Xác thực mật khẩu để xem số CCCD đầy đủ trên Web Admin");
            sendJson(ex, 200, "{\"unlocked\":true}");
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleMe(HttpExchange ex) throws IOException {
        User u = requireAuth(ex);
        if (u == null) return;
        String token = extractToken(ex);
        if (token != null) {
            unlockedIdCardTokens.remove(token);
        }
        sendJson(ex, 200, "{\"user\":" + userJson(u)
                + ",\"portalRunning\":" + PortalServer.getInstance().isRunning()
                + ",\"portalUrl\":\"" + esc(PortalServer.getInstance().getBaseUrl()) + "\"}");
    }

    private void handlePortalToggle(HttpExchange ex) throws IOException {
        User u = requireAuth(ex);
        if (u == null) return;
        PortalServer portal = PortalServer.getInstance();
        try {
            if (!portal.isRunning()) {
                for (int port = 8081; port <= 8085; port++) {
                    try {
                        portal.start(port);
                        break;
                    } catch (IOException ignored) {
                        if (port == 8085) throw ignored;
                    }
                }
            }
            sendJson(ex, 200, "{\"running\":" + portal.isRunning()
                    + ",\"url\":\"" + esc(portal.getBaseUrl()) + "\"}");
        } catch (Exception e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleCommandCenter(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.COMMAND_CENTER);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            List<FloorApartmentCard> cards = operationsDAO.getFloorMap(conn);
            List<DebtAgingRow> debts = operationsDAO.getDebtAging(conn);
            List<ExpiringResidenceRow> expiring = operationsDAO.getExpiringTemporaryResidences(conn, 15);

            StringBuilder sb = new StringBuilder("{\"cards\":[");
            for (int i = 0; i < cards.size(); i++) {
                FloorApartmentCard c = cards.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"apartmentId\":").append(c.apartmentId())
                        .append(",\"roomNumber\":\"").append(esc(c.roomNumber())).append('"')
                        .append(",\"floor\":").append(c.floor())
                        .append(",\"areaM2\":").append(num(c.areaM2()))
                        .append(",\"apartmentStatus\":\"").append(esc(c.apartmentStatus())).append('"')
                        .append(",\"ownerName\":\"").append(esc(c.ownerName())).append('"')
                        .append(",\"residentCount\":").append(c.residentCount())
                        .append(",\"motorbikeCount\":").append(c.motorbikeCount())
                        .append(",\"carCount\":").append(c.carCount())
                        .append(",\"billId\":").append(c.latestBillId() == null ? "null" : c.latestBillId())
                        .append(",\"periodName\":\"").append(esc(c.latestPeriodName())).append('"')
                        .append(",\"totalAmount\":").append(num(c.latestTotal()))
                        .append(",\"paidAmount\":").append(num(c.latestPaid()))
                        .append(",\"debtAmount\":").append(num(c.latestDebt()))
                        .append(",\"paymentStatus\":\"").append(esc(c.paymentStatus())).append("\"}");
            }
            sb.append("],\"debtAging\":[");
            for (int i = 0; i < debts.size(); i++) {
                DebtAgingRow d = debts.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"billId\":").append(d.billId())
                        .append(",\"roomNumber\":\"").append(esc(d.roomNumber())).append('"')
                        .append(",\"ownerName\":\"").append(esc(d.ownerName())).append('"')
                        .append(",\"periodName\":\"").append(esc(d.periodName())).append('"')
                        .append(",\"dueDate\":\"").append(d.dueDate() == null ? "" : d.dueDate()).append('"')
                        .append(",\"debtAmount\":").append(num(d.debtAmount()))
                        .append(",\"daysOverdue\":").append(d.daysOverdue())
                        .append(",\"agingBucket\":\"").append(esc(d.agingBucket())).append("\"}");
            }
            sb.append("],\"expiring\":[");
            for (int i = 0; i < expiring.size(); i++) {
                ExpiringResidenceRow e = expiring.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"fullName\":\"").append(esc(e.fullName())).append('"')
                        .append(",\"roomNumber\":\"").append(esc(e.roomNumber())).append('"')
                        .append(",\"changeType\":\"").append(esc(e.changeType())).append('"')
                        .append(",\"endDate\":\"").append(e.endDate() == null ? "" : e.endDate()).append('"')
                        .append(",\"daysRemaining\":").append(e.daysRemaining())
                        .append(",\"reason\":\"").append(esc(e.reason())).append("\"}");
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleVietQr(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.COMMAND_CENTER);
        if (u == null) return;
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        String room = q.getOrDefault("room", "BLUEMOON");
        String period = q.getOrDefault("period", "FEE");
        BigDecimal amount = BigDecimal.ZERO;
        try {
            amount = new BigDecimal(q.getOrDefault("amount", "0"));
        } catch (NumberFormatException ignored) {
        }
        String purpose = "BM " + room + " " + period;
        String payload = QrCodeGenerator.buildVietQrPayload(BANK_BIN, ACCOUNT_NO, amount, purpose);
        String svg = QrCodeGenerator.toSvg(payload, 128);
        sendJson(ex, 200, "{\"purpose\":\"" + esc(purpose) + "\",\"svg\":\"" + esc(svg) + "\"}");
    }

    private void handleNoticePdf(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.COMMAND_CENTER);
        if (u == null) return;
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        int aptId = -1;
        try {
            if (!q.getOrDefault("apartmentId", "").isBlank()) {
                aptId = Integer.parseInt(q.get("apartmentId").trim());
            }
        } catch (NumberFormatException ignored) {
        }
        String roomParam = q.getOrDefault("room", "").trim();

        try (Connection conn = DbConfigHelper.openConnection()) {
            List<FloorApartmentCard> cards = operationsDAO.getFloorMap(conn);
            int targetId = aptId;
            FloorApartmentCard card = cards.stream()
                    .filter(c -> (targetId > 0 && c.apartmentId() == targetId)
                            || (!roomParam.isEmpty() && c.roomNumber() != null && c.roomNumber().equalsIgnoreCase(roomParam)))
                    .findFirst().orElse(null);
            if (card == null) {
                sendJson(ex, 404, "{\"error\":\"Không tìm thấy căn hộ.\"}");
                return;
            }
            if (card.latestBillId() == null) {
                sendJson(ex, 400, "{\"error\":\"Căn hộ này chưa có kỳ hóa đơn để xuất phiếu báo thu PDF.\"}");
                return;
            }

            String dueText = card.latestDueDate() == null
                    ? DATE_FMT.format(LocalDate.now())
                    : DATE_FMT.format(card.latestDueDate());
            String safeRoom = (card.roomNumber() == null ? "Room" : card.roomNumber()).replaceAll("[^A-Za-z0-9_-]", "");

            Path tmp = Files.createTempFile("baothu_" + safeRoom + "_", ".pdf");
            byte[] pdfBytes;
            try {
                PaymentPdfExporter.exportPaymentNoticeWithQr(
                        tmp,
                        card.roomNumber(),
                        card.ownerName(),
                        card.latestPeriodName() == null ? "Kỳ hiện tại" : card.latestPeriodName(),
                        dueText,
                        card.latestTotal() == null ? BigDecimal.ZERO : card.latestTotal(),
                        card.latestPaid() == null ? BigDecimal.ZERO : card.latestPaid(),
                        card.latestDebt() == null ? BigDecimal.ZERO : card.latestDebt(),
                        BANK_NAME, BANK_BIN, ACCOUNT_NO, ACCOUNT_NAME
                );
                pdfBytes = Files.readAllBytes(tmp);
            } finally {
                Files.deleteIfExists(tmp);
            }

            AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "EXPORT_QR_NOTICE", "BILL",
                    String.valueOf(card.latestBillId()), "Web Admin xuất phiếu báo thu PDF VietQR cho " + card.roomNumber());

            ex.getResponseHeaders().set("Content-Type", "application/pdf");
            ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"PhieuBaoThu_" + safeRoom + ".pdf\"");
            ex.sendResponseHeaders(200, pdfBytes.length);
            ex.getResponseBody().write(pdfBytes);
            ex.close();
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleBills(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.PAYMENT);
        if (u == null) return;
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        String keyword = q.getOrDefault("keyword", "");
        String periodStr = q.getOrDefault("periodId", "");
        Integer periodId = periodStr.isEmpty() ? null : Integer.parseInt(periodStr);
        boolean debtOnly = "true".equalsIgnoreCase(q.getOrDefault("debtOnly", "false"));
        try {
            List<PaymentDAO.FeePeriodOption> periods = paymentService.listPeriods();
            List<PaymentDAO.BillSummary> bills = paymentService.listBills(keyword, periodId, debtOnly);
            StringBuilder sb = new StringBuilder("{\"periods\":[");
            for (int i = 0; i < periods.size(); i++) {
                PaymentDAO.FeePeriodOption p = periods.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"id\":").append(p.id()).append(",\"name\":\"").append(esc(p.name())).append("\"}");
            }
            sb.append("],\"bills\":[");
            for (int i = 0; i < bills.size(); i++) {
                PaymentDAO.BillSummary b = bills.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"billId\":").append(b.billId())
                        .append(",\"roomNumber\":\"").append(esc(b.roomNumber())).append('"')
                        .append(",\"periodName\":\"").append(esc(b.periodName())).append('"')
                        .append(",\"dueDate\":\"").append(b.dueDate() == null ? "" : b.dueDate()).append('"')
                        .append(",\"totalAmount\":").append(num(b.totalAmount()))
                        .append(",\"paidAmount\":").append(num(b.paidAmount()))
                        .append(",\"debtAmount\":").append(num(b.debtAmount()))
                        .append(",\"paymentStatus\":\"").append(esc(b.paymentStatus())).append("\"}");
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (Exception e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleReceipts(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.PAYMENT);
        if (u == null) return;
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        int billId = 0;
        int periodId = 0;
        try {
            if (!q.getOrDefault("billId", "").isBlank()) billId = Integer.parseInt(q.get("billId").trim());
        } catch (NumberFormatException ignored) {}
        try {
            if (!q.getOrDefault("periodId", "").isBlank()) periodId = Integer.parseInt(q.get("periodId").trim());
        } catch (NumberFormatException ignored) {}
        String keyword = q.getOrDefault("keyword", "").trim().toLowerCase();
        String method = q.getOrDefault("method", "").trim();
        String fromStr = q.getOrDefault("from", "").trim();
        String toStr = q.getOrDefault("to", "").trim();

        StringBuilder sql = new StringBuilder("""
                SELECT pr.receipt_id, pr.receipt_code, pr.bill_id, pr.amount_paid,
                       pr.payment_method, pr.payment_date, pr.notes,
                       COALESCE(a.room_number, '—') AS room_number,
                       COALESCE(fp.period_name, '—') AS period_name,
                       COALESCE(u.full_name, '—') AS collector_name,
                       COALESCE(own.full_name, '') AS owner_name,
                       b.total_amount AS bill_total,
                       b.paid_amount AS bill_paid,
                       b.debt_amount AS bill_debt
                  FROM payment_receipts pr
                  LEFT JOIN bills b ON b.bill_id = pr.bill_id
                  LEFT JOIN apartments a ON a.apartment_id = b.apartment_id
                  LEFT JOIN fee_periods fp ON fp.fee_period_id = b.fee_period_id
                  LEFT JOIN users u ON u.user_id = pr.collector_user_id
                  LEFT JOIN LATERAL (
                      SELECT r.full_name
                        FROM households h
                        JOIN residents r ON r.resident_id = h.owner_resident_id
                       WHERE h.apartment_id = a.apartment_id AND h.status = 'ACTIVE'
                       ORDER BY h.household_id DESC
                       LIMIT 1
                  ) own ON true
                 WHERE 1=1
                """);
        List<Object> params = new ArrayList<>();
        if (billId > 0) {
            sql.append(" AND pr.bill_id = ?");
            params.add(billId);
        }
        if (periodId > 0) {
            sql.append(" AND b.fee_period_id = ?");
            params.add(periodId);
        }
        if (!method.isEmpty()) {
            sql.append(" AND pr.payment_method = ?");
            params.add(method);
        }
        if (!fromStr.isEmpty()) {
            sql.append(" AND pr.payment_date >= ?");
            params.add(Date.valueOf(LocalDate.parse(fromStr)));
        }
        if (!toStr.isEmpty()) {
            sql.append(" AND pr.payment_date <= ?");
            params.add(Date.valueOf(LocalDate.parse(toStr)));
        }
        if (!keyword.isEmpty()) {
            String like = "%" + keyword + "%";
            sql.append("""
                     AND (LOWER(pr.receipt_code) LIKE ?
                          OR LOWER(COALESCE(a.room_number, '')) LIKE ?
                          OR LOWER(COALESCE(own.full_name, '')) LIKE ?
                          OR LOWER(COALESCE(fp.period_name, '')) LIKE ?
                          OR LOWER(COALESCE(u.full_name, '')) LIKE ?
                          OR LOWER(COALESCE(pr.notes, '')) LIKE ?)
                    """);
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append(" ORDER BY pr.payment_date DESC, pr.receipt_id DESC");

        try (Connection conn = DbConfigHelper.openConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            List<PaymentDAO.FeePeriodOption> periods = paymentService.listPeriods();
            StringBuilder sb = new StringBuilder("{\"periods\":[");
            for (int i = 0; i < periods.size(); i++) {
                PaymentDAO.FeePeriodOption p = periods.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"id\":").append(p.id()).append(",\"name\":\"").append(esc(p.name())).append("\"}");
            }
            sb.append("],\"receipts\":[");
            boolean first = true;
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    if (!first) sb.append(',');
                    first = false;
                    Date pd = rs.getDate("payment_date");
                    sb.append("{\"receiptId\":").append(rs.getInt("receipt_id"))
                            .append(",\"receiptCode\":\"").append(esc(rs.getString("receipt_code"))).append('"')
                            .append(",\"billId\":").append(rs.getInt("bill_id"))
                            .append(",\"roomNumber\":\"").append(esc(rs.getString("room_number"))).append('"')
                            .append(",\"ownerName\":\"").append(esc(rs.getString("owner_name"))).append('"')
                            .append(",\"periodName\":\"").append(esc(rs.getString("period_name"))).append('"')
                            .append(",\"collectorName\":\"").append(esc(rs.getString("collector_name"))).append('"')
                            .append(",\"paymentDate\":\"").append(pd == null ? "" : pd.toString()).append('"')
                            .append(",\"amountPaid\":").append(num(rs.getBigDecimal("amount_paid")))
                            .append(",\"billTotal\":").append(num(rs.getBigDecimal("bill_total")))
                            .append(",\"billPaid\":").append(num(rs.getBigDecimal("bill_paid")))
                            .append(",\"billDebt\":").append(num(rs.getBigDecimal("bill_debt")))
                            .append(",\"paymentMethod\":\"").append(esc(rs.getString("payment_method"))).append('"')
                            .append(",\"notes\":\"").append(esc(rs.getString("notes"))).append("\"}");
                }
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (Exception e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleReceiptPdf(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.PAYMENT);
        if (u == null) return;
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        int receiptId;
        try {
            receiptId = Integer.parseInt(q.getOrDefault("receiptId", "0"));
        } catch (NumberFormatException e) {
            sendJson(ex, 400, "{\"error\":\"Mã biên lai không hợp lệ.\"}");
            return;
        }
        String sql = """
                SELECT pr.receipt_id, pr.receipt_code, pr.bill_id, pr.collector_user_id,
                       pr.amount_paid, pr.payment_method, pr.payment_date, pr.notes,
                       a.room_number, u.full_name AS collector_name
                  FROM payment_receipts pr
                  JOIN bills b ON b.bill_id = pr.bill_id
                  JOIN apartments a ON a.apartment_id = b.apartment_id
                  JOIN users u ON u.user_id = pr.collector_user_id
                 WHERE pr.receipt_id = ?
                 LIMIT 1
                """;
        try (Connection conn = DbConfigHelper.openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, receiptId);
            PaymentReceipt receipt;
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    sendJson(ex, 404, "{\"error\":\"Không tìm thấy biên lai.\"}");
                    return;
                }
                Date pd = rs.getDate("payment_date");
                receipt = new PaymentReceipt(
                        rs.getInt("receipt_id"),
                        rs.getString("receipt_code"),
                        rs.getInt("bill_id"),
                        rs.getInt("collector_user_id"),
                        rs.getBigDecimal("amount_paid"),
                        rs.getString("payment_method"),
                        pd == null ? LocalDate.now() : pd.toLocalDate(),
                        rs.getString("notes"),
                        rs.getString("room_number"),
                        rs.getString("collector_name")
                );
            }
            String safeCode = receipt.receiptCode().replaceAll("[^A-Za-z0-9_-]", "");
            Path tmp = Files.createTempFile("bienlai_" + safeCode + "_", ".pdf");
            byte[] pdfBytes;
            try {
                PaymentPdfExporter.exportReceipt(tmp, receipt);
                pdfBytes = Files.readAllBytes(tmp);
            } finally {
                Files.deleteIfExists(tmp);
            }
            AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "EXPORT_RECEIPT_PDF", "RECEIPT",
                    receipt.receiptCode(), "Web Admin xuất PDF biên lai " + receipt.receiptCode());

            ex.getResponseHeaders().set("Content-Type", "application/pdf");
            ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"BienLai_" + safeCode + ".pdf\"");
            ex.sendResponseHeaders(200, pdfBytes.length);
            ex.getResponseBody().write(pdfBytes);
            ex.close();
        } catch (Exception e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleRecordPayment(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        User u = requireFeature(ex, Feature.PAYMENT);
        if (u == null) return;
        try {
            Map<String, String> body = parseFlatJson(readBody(ex));
            int billId = Integer.parseInt(body.getOrDefault("billId", "0"));
            BigDecimal tendered = new BigDecimal(body.getOrDefault("amount", "0"));
            BigDecimal debt = new BigDecimal(body.getOrDefault("debt", "0"));
            BigDecimal applied = PaymentService.paymentAmount(tendered, debt);
            String method = body.getOrDefault("method", "Chuyển khoản");
            LocalDate date = LocalDate.parse(body.getOrDefault("date", LocalDate.now().toString()));
            String notes = body.getOrDefault("notes", "");
            String code = PaymentService.newReceiptCode();
            PaymentReceipt created = paymentService.recordPayment(billId, u.getUserId(), applied, method, date, notes, code);
            try (Connection conn = DbConfigHelper.openConnection()) {
                AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "WEB_PAYMENT", "BILL",
                        String.valueOf(billId), "Thu phí Web Admin " + created.receiptCode() + ": " + applied);
            }
            sendJson(ex, 200, "{\"receiptCode\":\"" + esc(created.receiptCode()) + "\",\"amountPaid\":" + num(created.amountPaid()) + "}");
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleStatistics(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.STATISTICS);
        if (u == null) return;
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        try {
            String fromRaw = q.getOrDefault("from", "").trim();
            String toRaw = q.getOrDefault("to", "").trim();
            String granRaw = q.getOrDefault("granularity", "").trim();
            LocalDate from = fromRaw.isEmpty() ? LocalDate.now().withDayOfYear(1) : LocalDate.parse(fromRaw);
            LocalDate to = toRaw.isEmpty() ? LocalDate.now() : LocalDate.parse(toRaw);
            if (from.isAfter(to)) {
                sendJson(ex, 400, "{\"error\":\"Khoảng thời gian không hợp lệ: Từ ngày không được lớn hơn Đến ngày.\"}");
                return;
            }
            Granularity gran = granRaw.isEmpty() ? Granularity.MONTH : Granularity.valueOf(granRaw);

            List<StatisticService.RevenuePoint> points = statisticService.revenue(from, to, gran);
            List<PaymentDAO.BillSummary> bills = statisticService.billsInRange(from, to, gran);
            List<PaymentDAO.BillSummary> debts = statisticService.debtsInRange(from, to, gran);

            BigDecimal totalRevenue = points.stream().map(StatisticService.RevenuePoint::amount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal totalDebt = debts.stream().map(PaymentDAO.BillSummary::debtAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal totalBilled = bills.stream().map(PaymentDAO.BillSummary::totalAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal totalPaid = bills.stream().map(PaymentDAO.BillSummary::paidAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal completionRate = totalBilled.signum() > 0
                    ? totalPaid.multiply(new BigDecimal("100")).divide(totalBilled, 1, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            long paidCount = bills.stream().filter(b -> b.debtAmount().signum() <= 0).count();
            long partialCount = bills.stream().filter(b -> b.debtAmount().signum() > 0 && b.paidAmount().signum() > 0).count();
            long unpaidCount = bills.stream().filter(b -> b.debtAmount().signum() > 0 && b.paidAmount().signum() <= 0).count();

            StringBuilder sb = new StringBuilder("{");
            sb.append("\"totalRevenue\":").append(num(totalRevenue))
                    .append(",\"totalDebt\":").append(num(totalDebt))
                    .append(",\"completionRate\":").append(completionRate)
                    .append(",\"paidCount\":").append(paidCount)
                    .append(",\"partialCount\":").append(partialCount)
                    .append(",\"unpaidCount\":").append(unpaidCount)
                    .append(",\"totalBills\":").append(bills.size())
                    .append(",\"revenuePoints\":[");
            for (int i = 0; i < points.size(); i++) {
                StatisticService.RevenuePoint p = points.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"period\":\"").append(esc(p.period())).append("\",\"amount\":").append(num(p.amount())).append('}');
            }
            sb.append("],\"debts\":[");
            for (int i = 0; i < debts.size(); i++) {
                PaymentDAO.BillSummary d = debts.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"billId\":").append(d.billId())
                        .append(",\"roomNumber\":\"").append(esc(d.roomNumber())).append('"')
                        .append(",\"periodName\":\"").append(esc(d.periodName())).append('"')
                        .append(",\"debtAmount\":").append(num(d.debtAmount())).append('}');
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (Exception e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleApartments(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.HOUSEHOLD_MANAGEMENT);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                Map<String, String> body = parseFlatJson(readBody(ex));
                String idStr = body.getOrDefault("apartmentId", "").trim();
                String room = body.getOrDefault("roomNumber", "").trim();
                int floor = Integer.parseInt(body.getOrDefault("floor", "1"));
                BigDecimal area = new BigDecimal(body.getOrDefault("areaM2", "75"));
                String status = body.getOrDefault("status", "VACANT");
                if (room.isEmpty()) {
                    sendJson(ex, 400, "{\"error\":\"Số phòng không được để trống\"}");
                    return;
                }
                if (idStr.isEmpty()) {
                    String sql = "INSERT INTO apartments (room_number, floor, area_m2, motorbike_count, car_count, status) VALUES (?, ?, ?, 0, 0, ?)";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setString(1, room);
                        ps.setInt(2, floor);
                        ps.setBigDecimal(3, area);
                        ps.setString(4, status);
                        ps.executeUpdate();
                    }
                } else {
                    int moto = Integer.parseInt(body.getOrDefault("motorbikeCount", "0"));
                    int car = Integer.parseInt(body.getOrDefault("carCount", "0"));
                    String sql = "UPDATE apartments SET room_number=?, floor=?, area_m2=?, motorbike_count=?, car_count=?, status=? WHERE apartment_id=?";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setString(1, room);
                        ps.setInt(2, floor);
                        ps.setBigDecimal(3, area);
                        ps.setInt(4, moto);
                        ps.setInt(5, car);
                        ps.setString(6, status);
                        ps.setInt(7, Integer.parseInt(idStr));
                        ps.executeUpdate();
                    }
                }
                sendJson(ex, 200, "{\"ok\":true}");
                return;
            }
            List<FloorApartmentCard> cards = operationsDAO.getFloorMap(conn);
            StringBuilder sb = new StringBuilder("{\"apartments\":[");
            for (int i = 0; i < cards.size(); i++) {
                FloorApartmentCard c = cards.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"apartmentId\":").append(c.apartmentId())
                        .append(",\"roomNumber\":\"").append(esc(c.roomNumber())).append('"')
                        .append(",\"floor\":").append(c.floor())
                        .append(",\"areaM2\":").append(num(c.areaM2()))
                        .append(",\"status\":\"").append(esc(c.apartmentStatus())).append('"')
                        .append(",\"ownerName\":\"").append(esc(c.ownerName())).append('"')
                        .append(",\"residentCount\":").append(c.residentCount())
                        .append(",\"motorbikeCount\":").append(c.motorbikeCount())
                        .append(",\"carCount\":").append(c.carCount()).append('}');
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (Exception e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleHouseholds(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.HOUSEHOLD_MANAGEMENT);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            ensureHouseholdHistoryTable(conn);

            if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                Map<String, String> body = parseFlatJson(readBody(ex));
                String action = body.getOrDefault("action", "").trim();
                boolean prevAuto = conn.getAutoCommit();
                conn.setAutoCommit(false);
                try {
                    if ("create".equals(action)) {
                        String code = body.getOrDefault("householdCode", "").trim().toUpperCase();
                        int apartmentId = Integer.parseInt(body.getOrDefault("apartmentId", "0"));
                        String dateRaw = body.getOrDefault("dateIssued", "").trim();
                        String status = body.getOrDefault("status", "ACTIVE").trim().toUpperCase();
                        int ownerResidentId = Integer.parseInt(body.getOrDefault("ownerResidentId", "0"));

                        if (code.isEmpty() || !code.startsWith("HK-")) {
                            throw new IllegalArgumentException("Mã sổ hộ khẩu phải bắt đầu bằng \"HK-\" (ví dụ: HK-P601).");
                        }
                        if (apartmentId <= 0) {
                            throw new IllegalArgumentException("Vui lòng chọn căn hộ hợp lệ.");
                        }
                        if (!"ACTIVE".equals(status) && !"MOVED".equals(status) && !"TRANSFERRED".equals(status)) {
                            throw new IllegalArgumentException("Trạng thái hộ khẩu không hợp lệ.");
                        }
                        if ("ACTIVE".equals(status)) {
                            ensureApartmentHasNoActiveHousehold(conn, apartmentId);
                        }
                        LocalDate issued = dateRaw.isEmpty() ? LocalDate.now() : LocalDate.parse(dateRaw);

                        Integer finalOwnerId = null;
                        if (ownerResidentId > 0) {
                            try (PreparedStatement ps = conn.prepareStatement(
                                    "SELECT household_id FROM residents WHERE resident_id = ?")) {
                                ps.setInt(1, ownerResidentId);
                                try (ResultSet rs = ps.executeQuery()) {
                                    if (!rs.next()) {
                                        throw new IllegalArgumentException("Không tìm thấy nhân khẩu được chọn làm chủ hộ.");
                                    }
                                    int curHh = rs.getInt("household_id");
                                    if (!rs.wasNull() && curHh > 0) {
                                        throw new IllegalStateException("Nhân khẩu này đang thuộc hộ khẩu khác, hãy dùng chức năng Tách hộ hoặc Chuyển khẩu.");
                                    }
                                }
                            }
                            finalOwnerId = ownerResidentId;
                        }

                        int newId;
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO households (household_code, apartment_id, owner_resident_id, date_issued, status) VALUES (?, ?, ?, ?, ?) RETURNING household_id")) {
                            ps.setString(1, code);
                            ps.setInt(2, apartmentId);
                            if (finalOwnerId == null) ps.setNull(3, java.sql.Types.INTEGER);
                            else ps.setInt(3, finalOwnerId);
                            ps.setDate(4, Date.valueOf(issued));
                            ps.setString(5, status);
                            try (ResultSet rs = ps.executeQuery()) {
                                rs.next();
                                newId = rs.getInt(1);
                            }
                        } catch (SQLException sqlEx) {
                            if ("23505".equals(sqlEx.getSQLState())) {
                                throw new IllegalStateException("Mã sổ hộ khẩu \"" + code + "\" đã tồn tại.");
                            }
                            throw sqlEx;
                        }

                        if (finalOwnerId != null) {
                            try (PreparedStatement ps = conn.prepareStatement(
                                    "UPDATE residents SET household_id = ?, relation_with_owner = 'Chủ hộ' WHERE resident_id = ?")) {
                                ps.setInt(1, newId);
                                ps.setInt(2, finalOwnerId);
                                ps.executeUpdate();
                            }
                            if ("ACTIVE".equals(status)) {
                                try (PreparedStatement ps = conn.prepareStatement(
                                        "UPDATE apartments SET status = 'OCCUPIED' WHERE apartment_id = ?")) {
                                    ps.setInt(1, apartmentId);
                                    ps.executeUpdate();
                                }
                            }
                        }

                        insertHouseholdHistory(conn, newId, code, "CREATE",
                                "Lập mới sổ hộ khẩu " + code + " tại căn hộ ID " + apartmentId);
                        AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "CREATE_HOUSEHOLD", "HOUSEHOLD",
                                code, "Lập sổ hộ khẩu mới " + code);
                        conn.commit();
                        sendJson(ex, 201, "{\"ok\":true,\"householdId\":" + newId + "}");
                        return;
                    }

                    if ("split".equals(action)) {
                        int sourceId = Integer.parseInt(body.getOrDefault("sourceHouseholdId", "0"));
                        String newCode = body.getOrDefault("newHouseholdCode", "").trim().toUpperCase();
                        int targetApartmentId = Integer.parseInt(body.getOrDefault("targetApartmentId", "0"));
                        String splitDateRaw = body.getOrDefault("splitDate", "").trim();
                        int newOwnerId = Integer.parseInt(body.getOrDefault("newOwnerResidentId", "0"));
                        List<Integer> movingIds = parseIntList(body.getOrDefault("movingIds", ""));
                        Map<Integer, String> relMap = parseRelationPairs(body.getOrDefault("relations", ""));

                        if (sourceId <= 0) throw new IllegalArgumentException("Sổ hộ khẩu nguồn không hợp lệ.");
                        if (newCode.isEmpty() || !newCode.startsWith("HK-")) {
                            throw new IllegalArgumentException("Mã sổ hộ khẩu mới phải bắt đầu bằng \"HK-\" (ví dụ: HK-P604).");
                        }
                        if (targetApartmentId <= 0) throw new IllegalArgumentException("Vui lòng chọn căn hộ đích.");
                        if (movingIds.isEmpty()) throw new IllegalArgumentException("Phải chọn ít nhất một thành viên để tách hộ.");
                        if (!movingIds.contains(newOwnerId)) {
                            throw new IllegalArgumentException("Chủ hộ mới phải nằm trong danh sách thành viên được tách.");
                        }

                        String sourceCode = requireHouseholdCode(conn, sourceId);
                        ensureApartmentHasNoActiveHousehold(conn, targetApartmentId);
                        verifyResidentsBelongToHousehold(conn, movingIds, sourceId);

                        LocalDate splitDate = splitDateRaw.isEmpty() ? LocalDate.now() : LocalDate.parse(splitDateRaw);
                        int newHouseholdId;
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO households (household_code, apartment_id, owner_resident_id, date_issued, status) VALUES (?, ?, ?, ?, 'ACTIVE') RETURNING household_id")) {
                            ps.setString(1, newCode);
                            ps.setInt(2, targetApartmentId);
                            ps.setInt(3, newOwnerId);
                            ps.setDate(4, Date.valueOf(splitDate));
                            try (ResultSet rs = ps.executeQuery()) {
                                rs.next();
                                newHouseholdId = rs.getInt(1);
                            }
                        } catch (SQLException sqlEx) {
                            if ("23505".equals(sqlEx.getSQLState())) {
                                throw new IllegalStateException("Mã sổ hộ khẩu \"" + newCode + "\" đã tồn tại.");
                            }
                            throw sqlEx;
                        }

                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE residents SET household_id = ?, relation_with_owner = ? WHERE resident_id = ?")) {
                            for (Integer rid : movingIds) {
                                String rel = rid == newOwnerId ? "Chủ hộ" : relMap.getOrDefault(rid, "Thành viên");
                                ps.setInt(1, newHouseholdId);
                                ps.setString(2, rel.isBlank() ? "Thành viên" : rel);
                                ps.setInt(3, rid);
                                ps.executeUpdate();
                            }
                        }

                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE apartments SET status = 'OCCUPIED' WHERE apartment_id = ?")) {
                            ps.setInt(1, targetApartmentId);
                            ps.executeUpdate();
                        }

                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO demographic_changes (resident_id, household_id, change_type, start_date, reason) VALUES (?, ?, 'Tách hộ', ?, ?)")) {
                            ps.setInt(1, newOwnerId);
                            ps.setInt(2, sourceId);
                            ps.setDate(3, Date.valueOf(splitDate));
                            ps.setString(4, "Tách " + movingIds.size() + " thành viên sang sổ " + newCode);
                            ps.executeUpdate();
                        }

                        clearOwnerIfMoved(conn, sourceId, movingIds);
                        closeHouseholdIfEmpty(conn, sourceId, "TRANSFERRED");

                        insertHouseholdHistory(conn, newHouseholdId, newCode, "SPLIT",
                                "Tách " + movingIds.size() + " thành viên từ hộ " + sourceCode + " thành sổ mới " + newCode);
                        insertHouseholdHistory(conn, sourceId, sourceCode, "SPLIT",
                                "Tách " + movingIds.size() + " thành viên sang hộ " + newCode);
                        AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "SPLIT_HOUSEHOLD", "HOUSEHOLD",
                                newCode, "Tách " + movingIds.size() + " thành viên từ " + sourceCode + " sang " + newCode);
                        conn.commit();
                        sendJson(ex, 200, "{\"ok\":true,\"householdId\":" + newHouseholdId + "}");
                        return;
                    }

                    if ("move-apartment".equals(action)) {
                        int householdId = Integer.parseInt(body.getOrDefault("householdId", "0"));
                        int targetApartmentId = Integer.parseInt(body.getOrDefault("targetApartmentId", "0"));
                        if (householdId <= 0 || targetApartmentId <= 0) {
                            throw new IllegalArgumentException("Vui lòng chọn sổ hộ khẩu và căn hộ đích hợp lệ.");
                        }
                        String hhCode;
                        int oldAptId;
                        String hhStatus;
                        try (PreparedStatement ps = conn.prepareStatement(
                                "SELECT household_code, apartment_id, status FROM households WHERE household_id = ?")) {
                            ps.setInt(1, householdId);
                            try (ResultSet rs = ps.executeQuery()) {
                                if (!rs.next()) throw new IllegalArgumentException("Không tìm thấy sổ hộ khẩu.");
                                hhCode = rs.getString("household_code");
                                oldAptId = rs.getInt("apartment_id");
                                hhStatus = rs.getString("status");
                            }
                        }
                        if (!"ACTIVE".equalsIgnoreCase(hhStatus)) {
                            throw new IllegalStateException("Chỉ có thể chuyển căn hộ cho sổ hộ khẩu đang ACTIVE.");
                        }
                        if (oldAptId == targetApartmentId) {
                            throw new IllegalArgumentException("Căn hộ đích trùng với căn hộ hiện tại.");
                        }
                        ensureNoUnpaidInvoices(conn, householdId, "chuyển căn hộ");
                        ensureApartmentHasNoActiveHousehold(conn, targetApartmentId);

                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE households SET apartment_id = ? WHERE household_id = ?")) {
                            ps.setInt(1, targetApartmentId);
                            ps.setInt(2, householdId);
                            ps.executeUpdate();
                        }
                        syncApartmentVacantIfNoActiveHousehold(conn, oldAptId);
                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE apartments SET status = 'OCCUPIED' WHERE apartment_id = ?")) {
                            ps.setInt(1, targetApartmentId);
                            ps.executeUpdate();
                        }

                        insertHouseholdHistory(conn, householdId, hhCode, "TRANSFER",
                                "Chuyển hộ khẩu " + hhCode + " sang căn hộ ID " + targetApartmentId);
                        AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "TRANSFER_HOUSEHOLD_APARTMENT", "HOUSEHOLD",
                                hhCode, "Chuyển hộ " + hhCode + " sang căn hộ mới");
                        conn.commit();
                        sendJson(ex, 200, "{\"ok\":true}");
                        return;
                    }

                    if ("move".equals(action)) {
                        int householdId = Integer.parseInt(body.getOrDefault("householdId", "0"));
                        String dest = body.getOrDefault("destinationAddress", "").trim();
                        if (householdId <= 0) throw new IllegalArgumentException("Mã sổ hộ khẩu không hợp lệ.");

                        String hhCode;
                        String hhStatus;
                        Integer aptId = null;
                        Integer ownerId = null;
                        try (PreparedStatement ps = conn.prepareStatement(
                                "SELECT household_code, status, apartment_id, owner_resident_id FROM households WHERE household_id = ?")) {
                            ps.setInt(1, householdId);
                            try (ResultSet rs = ps.executeQuery()) {
                                if (!rs.next()) throw new IllegalArgumentException("Không tìm thấy sổ hộ khẩu.");
                                hhCode = rs.getString("household_code");
                                hhStatus = rs.getString("status");
                                int a = rs.getInt("apartment_id");
                                if (!rs.wasNull() && a > 0) aptId = a;
                                int o = rs.getInt("owner_resident_id");
                                if (!rs.wasNull() && o > 0) ownerId = o;
                            }
                        }
                        if (!"ACTIVE".equalsIgnoreCase(hhStatus)) {
                            throw new IllegalStateException("Chỉ có thể đánh dấu chuyển đi cho sổ hộ khẩu đang ACTIVE.");
                        }
                        ensureNoUnpaidInvoices(conn, householdId, "chuyển đi");

                        if (ownerId != null) {
                            try (PreparedStatement ps = conn.prepareStatement(
                                    "INSERT INTO demographic_changes (resident_id, household_id, change_type, start_date, destination_address, reason) VALUES (?, ?, 'Chuyển đi', ?, ?, ?)")) {
                                ps.setInt(1, ownerId);
                                ps.setInt(2, householdId);
                                ps.setDate(3, Date.valueOf(LocalDate.now()));
                                if (dest.isEmpty()) ps.setNull(4, java.sql.Types.VARCHAR);
                                else ps.setString(4, dest);
                                ps.setString(5, "Chuyển cả hộ khẩu " + hhCode + " ra khỏi chung cư");
                                ps.executeUpdate();
                            }
                        }

                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE residents SET household_id = NULL, relation_with_owner = 'Khác', status = 'Đã chuyển đi' WHERE household_id = ?")) {
                            ps.setInt(1, householdId);
                            ps.executeUpdate();
                        }
                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE households SET status = 'MOVED', owner_resident_id = NULL WHERE household_id = ?")) {
                            ps.setInt(1, householdId);
                            ps.executeUpdate();
                        }
                        if (aptId != null) {
                            syncApartmentVacantIfNoActiveHousehold(conn, aptId);
                        }
                        insertHouseholdHistory(conn, householdId, hhCode, "MOVE",
                                "Đánh dấu hộ khẩu " + hhCode + " chuyển đi (MOVED)" + (dest.isEmpty() ? "" : " tới: " + dest));
                        AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "MOVE_HOUSEHOLD", "HOUSEHOLD",
                                hhCode, "Chuyển đi hộ khẩu " + hhCode);
                        conn.commit();
                        sendJson(ex, 200, "{\"ok\":true}");
                        return;
                    }

                    if ("merge".equals(action)) {
                        int sourceId = Integer.parseInt(body.getOrDefault("sourceHouseholdId", "0"));
                        int targetId = Integer.parseInt(body.getOrDefault("targetHouseholdId", "0"));
                        if (sourceId <= 0 || targetId <= 0) {
                            throw new IllegalArgumentException("Mã sổ hộ khẩu nguồn/đích không hợp lệ.");
                        }
                        if (sourceId == targetId) {
                            throw new IllegalArgumentException("Không thể nhập hộ khẩu vào chính nó.");
                        }
                        String sourceCode = requireHouseholdCode(conn, sourceId);
                        String targetCode = requireHouseholdCode(conn, targetId);
                        ensureNoUnpaidInvoices(conn, sourceId, "nhập hộ");

                        List<Integer> memberIds = new ArrayList<>();
                        try (PreparedStatement ps = conn.prepareStatement(
                                "SELECT resident_id FROM residents WHERE household_id = ? ORDER BY resident_id")) {
                            ps.setInt(1, sourceId);
                            try (ResultSet rs = ps.executeQuery()) {
                                while (rs.next()) memberIds.add(rs.getInt(1));
                            }
                        }
                        if (memberIds.isEmpty()) {
                            throw new IllegalStateException("Hộ khẩu nguồn không có thành viên nào để nhập.");
                        }

                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE residents SET household_id = ?, relation_with_owner = 'Thành viên' WHERE resident_id = ?")) {
                            for (Integer rid : memberIds) {
                                ps.setInt(1, targetId);
                                ps.setInt(2, rid);
                                ps.executeUpdate();
                            }
                        }
                        reopenHouseholdIfHasMembers(conn, targetId, memberIds.get(0));
                        clearOwnerIfMoved(conn, sourceId, memberIds);
                        closeHouseholdIfEmpty(conn, sourceId, "TRANSFERRED");

                        insertHouseholdHistory(conn, sourceId, sourceCode, "MERGE",
                                "Nhập " + memberIds.size() + " thành viên sang hộ " + targetCode);
                        insertHouseholdHistory(conn, targetId, targetCode, "MERGE",
                                "Nhận " + memberIds.size() + " thành viên từ hộ " + sourceCode);
                        AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "MERGE_HOUSEHOLD", "HOUSEHOLD",
                                sourceCode + "->" + targetCode, "Nhập hộ " + sourceCode + " vào " + targetCode);
                        conn.commit();
                        sendJson(ex, 200, "{\"ok\":true}");
                        return;
                    }

                    if ("transfer-members".equals(action)) {
                        int sourceId = Integer.parseInt(body.getOrDefault("sourceHouseholdId", "0"));
                        int targetId = Integer.parseInt(body.getOrDefault("targetHouseholdId", "0"));
                        List<Integer> movingIds = parseIntList(body.getOrDefault("movingIds", ""));
                        String newStatus = body.getOrDefault("newStatus", "").trim();
                        if (sourceId <= 0 || targetId <= 0 || sourceId == targetId) {
                            throw new IllegalArgumentException("Sổ hộ khẩu nguồn và đích phải hợp lệ và khác nhau.");
                        }
                        if (movingIds.isEmpty()) {
                            throw new IllegalArgumentException("Vui lòng chọn ít nhất một nhân khẩu để chuyển khẩu.");
                        }
                        String sourceCode = requireHouseholdCode(conn, sourceId);
                        String targetCode = requireHouseholdCode(conn, targetId);
                        verifyResidentsBelongToHousehold(conn, movingIds, sourceId);

                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE residents SET household_id = ?, relation_with_owner = 'Thành viên' WHERE resident_id = ?")) {
                            for (Integer rid : movingIds) {
                                ps.setInt(1, targetId);
                                ps.setInt(2, rid);
                                ps.executeUpdate();
                            }
                        }
                        if (!newStatus.isEmpty()) {
                            try (PreparedStatement ps = conn.prepareStatement(
                                    "UPDATE residents SET status = ? WHERE resident_id = ?")) {
                                for (Integer rid : movingIds) {
                                    ps.setString(1, newStatus);
                                    ps.setInt(2, rid);
                                    ps.executeUpdate();
                                }
                            }
                        }
                        reopenHouseholdIfHasMembers(conn, targetId, movingIds.get(0));
                        clearOwnerIfMoved(conn, sourceId, movingIds);
                        closeHouseholdIfEmpty(conn, sourceId, "TRANSFERRED");

                        insertHouseholdHistory(conn, sourceId, sourceCode, "TRANSFER",
                                "Chuyển khẩu " + movingIds.size() + " nhân khẩu sang hộ " + targetCode);
                        insertHouseholdHistory(conn, targetId, targetCode, "TRANSFER",
                                "Tiếp nhận " + movingIds.size() + " nhân khẩu từ hộ " + sourceCode);
                        AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "TRANSFER_RESIDENTS", "HOUSEHOLD",
                                targetCode, "Chuyển khẩu " + movingIds.size() + " nhân khẩu từ " + sourceCode + " sang " + targetCode);
                        conn.commit();
                        sendJson(ex, 200, "{\"ok\":true}");
                        return;
                    }

                    if ("delete".equals(action)) {
                        int householdId = Integer.parseInt(body.getOrDefault("householdId", "0"));
                        if (householdId <= 0) throw new IllegalArgumentException("Mã sổ hộ khẩu không hợp lệ.");
                        String hhCode;
                        String hhStatus;
                        try (PreparedStatement ps = conn.prepareStatement(
                                "SELECT household_code, status FROM households WHERE household_id = ?")) {
                            ps.setInt(1, householdId);
                            try (ResultSet rs = ps.executeQuery()) {
                                if (!rs.next()) throw new IllegalArgumentException("Không tìm thấy sổ hộ khẩu.");
                                hhCode = rs.getString("household_code");
                                hhStatus = rs.getString("status");
                            }
                        }
                        if (!"MOVED".equalsIgnoreCase(hhStatus) && !"TRANSFERRED".equalsIgnoreCase(hhStatus)) {
                            throw new IllegalStateException("Chỉ được phép xóa sổ hộ khẩu ở trạng thái MOVED hoặc TRANSFERRED.");
                        }
                        try (PreparedStatement ps = conn.prepareStatement(
                                "SELECT COUNT(*) FROM residents WHERE household_id = ?")) {
                            ps.setInt(1, householdId);
                            try (ResultSet rs = ps.executeQuery()) {
                                if (rs.next() && rs.getInt(1) > 0) {
                                    throw new IllegalStateException("Không thể xóa vì sổ hộ khẩu vẫn còn thành viên.");
                                }
                            }
                        }
                        ensureNoUnpaidInvoices(conn, householdId, "xóa sổ hộ khẩu");
                        insertHouseholdHistory(conn, householdId, hhCode, "DELETE",
                                "Xóa vĩnh viễn sổ hộ khẩu " + hhCode + " ở trạng thái " + hhStatus);
                        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM households WHERE household_id = ?")) {
                            ps.setInt(1, householdId);
                            ps.executeUpdate();
                        }
                        AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "DELETE_HOUSEHOLD", "HOUSEHOLD",
                                hhCode, "Xóa sổ hộ khẩu " + hhCode);
                        conn.commit();
                        sendJson(ex, 200, "{\"ok\":true}");
                        return;
                    }

                    throw new IllegalArgumentException("Hành động hộ khẩu không hợp lệ.");
                } catch (Exception txEx) {
                    try {
                        conn.rollback();
                    } catch (SQLException ignored) {
                    }
                    int status = (txEx instanceof IllegalStateException && txEx.getMessage() != null
                            && txEx.getMessage().contains("đã tồn tại")) ? 409 : 400;
                    sendJson(ex, status, "{\"error\":\"" + esc(txEx.getMessage()) + "\"}");
                    return;
                } finally {
                    try {
                        conn.setAutoCommit(prevAuto);
                    } catch (SQLException ignored) {
                    }
                }
            }

            String sql = """
                    SELECT h.household_id, h.household_code, h.apartment_id, a.room_number,
                           h.owner_resident_id, r.full_name AS owner_name,
                           r.id_card AS owner_cccd, h.date_issued, h.status,
                           (SELECT COUNT(*) FROM residents res WHERE res.household_id = h.household_id) AS member_count
                      FROM households h
                      JOIN apartments a ON a.apartment_id = h.apartment_id
                      LEFT JOIN residents r ON r.resident_id = h.owner_resident_id
                     ORDER BY h.household_id ASC""";
            boolean unlocked = isIdCardUnlocked(ex);
            StringBuilder sb = new StringBuilder("{\"idCardUnlocked\":").append(unlocked).append(",\"households\":[");
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                boolean first = true;
                while (rs.next()) {
                    if (!first) sb.append(',');
                    first = false;
                    Date d = rs.getDate("date_issued");
                    int ownerId = rs.getInt("owner_resident_id");
                    boolean ownerNull = rs.wasNull();
                    sb.append("{\"householdId\":").append(rs.getInt("household_id"))
                            .append(",\"householdCode\":\"").append(esc(rs.getString("household_code"))).append('"')
                            .append(",\"apartmentId\":").append(rs.getInt("apartment_id"))
                            .append(",\"roomNumber\":\"").append(esc(rs.getString("room_number"))).append('"')
                            .append(",\"ownerResidentId\":").append(ownerNull ? "null" : ownerId)
                            .append(",\"ownerName\":\"").append(esc(rs.getString("owner_name"))).append('"')
                            .append(",\"ownerCccd\":\"").append(esc(formatIdCardForResponse(ex, rs.getString("owner_cccd")))).append('"')
                            .append(",\"dateIssued\":\"").append(d == null ? "" : d.toString()).append('"')
                            .append(",\"status\":\"").append(esc(rs.getString("status"))).append('"')
                            .append(",\"memberCount\":").append(rs.getInt("member_count")).append('}');
                }
            }
            sb.append("],\"apartments\":[");
            String aptSql = """
                    SELECT a.apartment_id, a.room_number, a.floor, a.status,
                           EXISTS(SELECT 1 FROM households h WHERE h.apartment_id = a.apartment_id AND h.status = 'ACTIVE') AS has_active
                      FROM apartments a
                     ORDER BY a.floor, a.room_number""";
            try (PreparedStatement ps = conn.prepareStatement(aptSql);
                 ResultSet rs = ps.executeQuery()) {
                boolean first = true;
                while (rs.next()) {
                    if (!first) sb.append(',');
                    first = false;
                    sb.append("{\"apartmentId\":").append(rs.getInt("apartment_id"))
                            .append(",\"roomNumber\":\"").append(esc(rs.getString("room_number"))).append('"')
                            .append(",\"floor\":").append(rs.getInt("floor"))
                            .append(",\"status\":\"").append(esc(rs.getString("status"))).append('"')
                            .append(",\"hasActiveHousehold\":").append(rs.getBoolean("has_active")).append('}');
                }
            }
            sb.append("],\"unassignedResidents\":[");
            String unSql = """
                    SELECT resident_id, full_name, dob, status
                      FROM residents
                     WHERE household_id IS NULL AND status <> 'Đã qua đời'
                     ORDER BY resident_id DESC""";
            try (PreparedStatement ps = conn.prepareStatement(unSql);
                 ResultSet rs = ps.executeQuery()) {
                boolean first = true;
                while (rs.next()) {
                    if (!first) sb.append(',');
                    first = false;
                    Date dob = rs.getDate("dob");
                    sb.append("{\"residentId\":").append(rs.getInt("resident_id"))
                            .append(",\"fullName\":\"").append(esc(rs.getString("full_name"))).append('"')
                            .append(",\"dob\":\"").append(dob == null ? "" : dob.toString()).append('"')
                            .append(",\"status\":\"").append(esc(rs.getString("status"))).append("\"}");
                }
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleHouseholdHistory(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.HOUSEHOLD_MANAGEMENT);
        if (u == null) return;
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        int hid = Integer.parseInt(q.getOrDefault("householdId", "0"));
        try (Connection conn = DbConfigHelper.openConnection()) {
            ensureHouseholdHistoryTable(conn);
            StringBuilder sb = new StringBuilder("{\"history\":[");
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT action_type, description, created_at FROM household_history WHERE household_id = ? ORDER BY created_at DESC, history_id DESC")) {
                ps.setInt(1, hid);
                try (ResultSet rs = ps.executeQuery()) {
                    boolean first = true;
                    while (rs.next()) {
                        if (!first) sb.append(',');
                        first = false;
                        java.sql.Timestamp ts = rs.getTimestamp("created_at");
                        sb.append("{\"actionType\":\"").append(esc(rs.getString("action_type"))).append('"')
                                .append(",\"description\":\"").append(esc(rs.getString("description"))).append('"')
                                .append(",\"createdAt\":\"").append(ts == null ? "" : esc(DT_FMT.format(ts.toLocalDateTime()))).append("\"}");
                    }
                }
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private static void ensureHouseholdHistoryTable(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
                CREATE TABLE IF NOT EXISTS household_history (
                    history_id SERIAL PRIMARY KEY,
                    household_id INT NOT NULL,
                    household_code VARCHAR(50) NOT NULL,
                    action_type VARCHAR(50) NOT NULL,
                    description TEXT,
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )""")) {
            ps.executeUpdate();
        }
    }

    private static void insertHouseholdHistory(Connection conn, int householdId, String code,
                                               String actionType, String description) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO household_history (household_id, household_code, action_type, description) VALUES (?, ?, ?, ?)")) {
            ps.setInt(1, householdId);
            ps.setString(2, code);
            ps.setString(3, actionType);
            ps.setString(4, description);
            ps.executeUpdate();
        }
    }

    private static String requireHouseholdCode(Connection conn, int householdId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT household_code FROM households WHERE household_id = ?")) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getString(1);
            }
        }
        throw new IllegalArgumentException("Không tìm thấy sổ hộ khẩu (ID: " + householdId + ").");
    }

    private static void ensureApartmentHasNoActiveHousehold(Connection conn, int apartmentId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT household_code FROM households WHERE apartment_id = ? AND status = 'ACTIVE'")) {
            ps.setInt(1, apartmentId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    throw new IllegalStateException("Căn hộ này đã có sổ hộ khẩu đang hoạt động ("
                            + rs.getString(1) + "). Không thể lập thêm hộ khẩu mới!");
                }
            }
        }
    }

    private static void ensureNoUnpaidInvoices(Connection conn, int householdId, String actionLabel) throws SQLException {
        String sql = """
                SELECT COUNT(*)
                  FROM bills b
                  JOIN households h ON h.apartment_id = b.apartment_id
                 WHERE h.household_id = ?
                   AND (COALESCE(b.debt_amount, 0) > 0
                        OR COALESCE(b.payment_status, '') NOT IN ('Đã nộp', 'PAID'))""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && rs.getInt(1) > 0) {
                    throw new IllegalStateException("Hộ khẩu hiện còn " + rs.getInt(1)
                            + " hóa đơn chưa thanh toán. Vui lòng tất toán công nợ trước khi " + actionLabel + "!");
                }
            }
        }
    }

    private static void verifyResidentsBelongToHousehold(Connection conn, List<Integer> residentIds, int householdId)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT household_id FROM residents WHERE resident_id = ?")) {
            for (Integer rid : residentIds) {
                ps.setInt(1, rid);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next() || rs.getInt(1) != householdId) {
                        throw new IllegalArgumentException("Nhân khẩu ID " + rid + " không thuộc hộ khẩu nguồn.");
                    }
                }
            }
        }
    }

    private static void clearOwnerIfMoved(Connection conn, int householdId, List<Integer> movedIds) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE households SET owner_resident_id = NULL WHERE household_id = ? AND owner_resident_id = ?")) {
            for (Integer rid : movedIds) {
                ps.setInt(1, householdId);
                ps.setInt(2, rid);
                ps.executeUpdate();
            }
        }
    }

    private static void reopenHouseholdIfHasMembers(Connection conn, int targetHouseholdId, int fallbackOwnerId)
            throws SQLException {
        String status = null;
        Integer apartmentId = null;
        Integer ownerId = null;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT status, apartment_id, owner_resident_id FROM households WHERE household_id = ?")) {
            ps.setInt(1, targetHouseholdId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    status = rs.getString("status");
                    int a = rs.getInt("apartment_id");
                    if (!rs.wasNull() && a > 0) apartmentId = a;
                    int o = rs.getInt("owner_resident_id");
                    if (!rs.wasNull() && o > 0) ownerId = o;
                }
            }
        }
        boolean needActivate = status != null && !"ACTIVE".equalsIgnoreCase(status);
        boolean needOwner = ownerId == null && fallbackOwnerId > 0;
        if (needActivate && apartmentId != null) {
            ensureApartmentHasNoActiveHousehold(conn, apartmentId);
        }
        if (needActivate || needOwner) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE households SET status = 'ACTIVE', owner_resident_id = ? WHERE household_id = ?")) {
                Integer finalOwner = ownerId != null ? ownerId : (fallbackOwnerId > 0 ? fallbackOwnerId : null);
                if (finalOwner != null) ps.setInt(1, finalOwner);
                else ps.setNull(1, java.sql.Types.INTEGER);
                ps.setInt(2, targetHouseholdId);
                ps.executeUpdate();
            }
            if (needOwner) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE residents SET relation_with_owner = 'Chủ hộ' WHERE resident_id = ?")) {
                    ps.setInt(1, fallbackOwnerId);
                    ps.executeUpdate();
                }
            }
        }
        if (apartmentId != null && needActivate) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE apartments SET status = 'OCCUPIED' WHERE apartment_id = ?")) {
                ps.setInt(1, apartmentId);
                ps.executeUpdate();
            }
        }
    }

    private static void closeHouseholdIfEmpty(Connection conn, int householdId, String newStatus) throws SQLException {
        int remaining = 0;
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM residents WHERE household_id = ?")) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) remaining = rs.getInt(1);
            }
        }
        if (remaining > 0) return;

        Integer aptId = null;
        try (PreparedStatement ps = conn.prepareStatement("SELECT apartment_id FROM households WHERE household_id = ?")) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int a = rs.getInt(1);
                    if (!rs.wasNull() && a > 0) aptId = a;
                }
            }
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE households SET status = ?, owner_resident_id = NULL WHERE household_id = ?")) {
            ps.setString(1, newStatus);
            ps.setInt(2, householdId);
            ps.executeUpdate();
        }
        if (aptId != null) {
            syncApartmentVacantIfNoActiveHousehold(conn, aptId);
        }
    }

    private static void syncApartmentVacantIfNoActiveHousehold(Connection conn, int apartmentId) throws SQLException {
        int activeCount = 0;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM households WHERE apartment_id = ? AND status = 'ACTIVE'")) {
            ps.setInt(1, apartmentId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) activeCount = rs.getInt(1);
            }
        }
        if (activeCount == 0) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE apartments SET status = 'VACANT' WHERE apartment_id = ?")) {
                ps.setInt(1, apartmentId);
                ps.executeUpdate();
            }
        }
    }

    private static List<Integer> parseIntList(String csv) {
        List<Integer> list = new ArrayList<>();
        if (csv == null || csv.isBlank()) return list;
        for (String part : csv.split(",")) {
            String t = part.trim();
            if (!t.isEmpty()) list.add(Integer.parseInt(t));
        }
        return list;
    }

    private static Map<Integer, String> parseRelationPairs(String raw) {
        Map<Integer, String> map = new HashMap<>();
        if (raw == null || raw.isBlank()) return map;
        for (String pair : raw.split("\\|")) {
            int colon = pair.indexOf(':');
            if (colon > 0) {
                int id = Integer.parseInt(pair.substring(0, colon).trim());
                map.put(id, pair.substring(colon + 1).trim());
            }
        }
        return map;
    }

    private void handleHouseholdMembers(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.HOUSEHOLD_MANAGEMENT);
        if (u == null) return;
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        int hid = Integer.parseInt(q.getOrDefault("householdId", "0"));
        String sql = "SELECT resident_id, full_name, dob, gender, id_card, relation_with_owner, phone, status "
                + "FROM residents WHERE household_id = ? ORDER BY resident_id";
        try (Connection conn = DbConfigHelper.openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, hid);
            try (ResultSet rs = ps.executeQuery()) {
                boolean unlocked = isIdCardUnlocked(ex);
                StringBuilder sb = new StringBuilder("{\"idCardUnlocked\":").append(unlocked).append(",\"members\":[");
                boolean first = true;
                while (rs.next()) {
                    if (!first) sb.append(',');
                    first = false;
                    Date dob = rs.getDate("dob");
                    sb.append("{\"residentId\":").append(rs.getInt("resident_id"))
                            .append(",\"fullName\":\"").append(esc(rs.getString("full_name"))).append('"')
                            .append(",\"dob\":\"").append(dob == null ? "" : dob.toString()).append('"')
                            .append(",\"gender\":\"").append(esc(rs.getString("gender"))).append('"')
                            .append(",\"idCard\":\"").append(esc(formatIdCardForResponse(ex, rs.getString("id_card")))).append('"')
                            .append(",\"relation\":\"").append(esc(rs.getString("relation_with_owner"))).append('"')
                            .append(",\"phone\":\"").append(esc(rs.getString("phone"))).append('"')
                            .append(",\"status\":\"").append(esc(rs.getString("status"))).append("\"}");
                }
                sb.append("]}");
                sendJson(ex, 200, sb.toString());
            }
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleResidents(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.RESIDENT_MANAGEMENT);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                Map<String, String> body = parseFlatJson(readBody(ex));
                int residentId = Integer.parseInt(body.getOrDefault("residentId", "0"));
                String fullName = body.getOrDefault("fullName", "").trim();
                String dobRaw = body.getOrDefault("dob", "").trim();
                String gender = body.getOrDefault("gender", "Nam").trim();
                String idCard = body.getOrDefault("idCard", "").trim();
                String relation = body.getOrDefault("relation", "").trim();
                String phone = body.getOrDefault("phone", "").trim();
                String hometown = body.getOrDefault("hometown", "").trim();
                String occupation = body.getOrDefault("occupation", "").trim();
                String status = body.getOrDefault("status", "Thường trú").trim();
                String hhRaw = body.getOrDefault("householdId", "").trim();

                if (fullName.isEmpty() || dobRaw.isEmpty() || relation.isEmpty()) {
                    sendJson(ex, 400, "{\"error\":\"Vui lòng nhập đầy đủ Họ tên, Ngày sinh và Quan hệ với chủ hộ.\"}");
                    return;
                }
                LocalDate dob = LocalDate.parse(dobRaw);
                if (dob.isAfter(LocalDate.now())) {
                    sendJson(ex, 400, "{\"error\":\"Ngày sinh không được lớn hơn ngày hiện tại.\"}");
                    return;
                }
                if (!"Nam".equals(gender) && !"Nữ".equals(gender) && !"Khác".equals(gender)) {
                    sendJson(ex, 400, "{\"error\":\"Giới tính phải là Nam, Nữ hoặc Khác.\"}");
                    return;
                }
                if (!"Thường trú".equals(status) && !"Tạm trú".equals(status)
                        && !"Tạm vắng".equals(status) && !"Đã chuyển đi".equals(status)
                        && !"Đã qua đời".equals(status)) {
                    sendJson(ex, 400, "{\"error\":\"Trạng thái cư trú không hợp lệ.\"}");
                    return;
                }
                boolean keepExistingIdCard = residentId > 0
                        && ("true".equalsIgnoreCase(body.getOrDefault("keepIdCard", "false"))
                        || (!isIdCardUnlocked(ex) && idCard.contains("*")));
                if (!keepExistingIdCard && !idCard.isEmpty() && !idCard.matches("\\d{9}|\\d{12}")) {
                    sendJson(ex, 400, "{\"error\":\"Số CCCD/CMND phải gồm 9 hoặc 12 chữ số.\"}");
                    return;
                }
                if (!phone.isEmpty() && !phone.matches("[0-9+\\-\\s]{8,15}")) {
                    sendJson(ex, 400, "{\"error\":\"Số điện thoại không đúng định dạng (8-15 ký tự số).\"}");
                    return;
                }

                if (residentId <= 0) {
                    String sqlIns = """
                            INSERT INTO residents (household_id, full_name, dob, gender, id_card,
                                                   relation_with_owner, phone, hometown, occupation, status)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            RETURNING resident_id""";
                    int newId;
                    try (PreparedStatement ps = conn.prepareStatement(sqlIns)) {
                        if (hhRaw.isEmpty()) ps.setNull(1, java.sql.Types.INTEGER);
                        else ps.setInt(1, Integer.parseInt(hhRaw));
                        ps.setString(2, fullName);
                        ps.setDate(3, Date.valueOf(dob));
                        ps.setString(4, gender);
                        if (idCard.isEmpty()) ps.setNull(5, java.sql.Types.VARCHAR);
                        else ps.setString(5, idCard);
                        ps.setString(6, relation);
                        ps.setString(7, phone);
                        ps.setString(8, hometown);
                        ps.setString(9, occupation);
                        ps.setString(10, status);
                        try (ResultSet rs = ps.executeQuery()) {
                            rs.next();
                            newId = rs.getInt(1);
                        }
                    } catch (SQLException sqlEx) {
                        if ("23505".equals(sqlEx.getSQLState())) {
                            sendJson(ex, 409, "{\"error\":\"Số CCCD/CMND này đã thuộc về cư dân khác.\"}");
                            return;
                        }
                        throw sqlEx;
                    }
                    AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "CREATE_RESIDENT", "RESIDENT",
                            String.valueOf(newId), "Thêm mới cư dân: " + fullName);
                    sendJson(ex, 200, "{\"ok\":true,\"residentId\":" + newId + "}");
                    return;
                }

                StringBuilder sqlUpd = new StringBuilder("""
                        UPDATE residents
                           SET full_name = ?, dob = ?, gender = ?,
                               relation_with_owner = ?, phone = ?, hometown = ?,
                               occupation = ?, status = ?
                        """);
                if (!keepExistingIdCard) {
                    sqlUpd.append(", id_card = ?");
                }
                boolean updateHh = !hhRaw.isEmpty();
                if (updateHh) {
                    sqlUpd.append(", household_id = ?");
                }
                sqlUpd.append(" WHERE resident_id = ?");

                try (PreparedStatement ps = conn.prepareStatement(sqlUpd.toString())) {
                    int idx = 1;
                    ps.setString(idx++, fullName);
                    ps.setDate(idx++, Date.valueOf(dob));
                    ps.setString(idx++, gender);
                    ps.setString(idx++, relation);
                    ps.setString(idx++, phone);
                    ps.setString(idx++, hometown);
                    ps.setString(idx++, occupation);
                    ps.setString(idx++, status);
                    if (!keepExistingIdCard) {
                        if (idCard.isEmpty()) ps.setNull(idx++, java.sql.Types.VARCHAR);
                        else ps.setString(idx++, idCard);
                    }
                    if (updateHh) {
                        ps.setInt(idx++, Integer.parseInt(hhRaw));
                    }
                    ps.setInt(idx, residentId);
                    int updated = ps.executeUpdate();
                    if (updated == 0) {
                        sendJson(ex, 404, "{\"error\":\"Không tìm thấy cư dân.\"}");
                        return;
                    }
                } catch (SQLException sqlEx) {
                    if ("23505".equals(sqlEx.getSQLState())) {
                        sendJson(ex, 409, "{\"error\":\"Số CCCD/CMND này đã thuộc về cư dân khác.\"}");
                        return;
                    }
                    throw sqlEx;
                }

                AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "UPDATE_RESIDENT", "RESIDENT",
                        String.valueOf(residentId), "Cập nhật thông tin cư dân: " + fullName);
                sendJson(ex, 200, "{\"ok\":true}");
                return;
            }

            String sql = """
                    SELECT r.resident_id, r.household_id, r.full_name, r.dob, r.gender, r.id_card, r.phone,
                           r.hometown, r.occupation, r.status, r.relation_with_owner,
                           a.room_number, h.household_code
                      FROM residents r
                      LEFT JOIN households h ON h.household_id = r.household_id
                      LEFT JOIN apartments a ON a.apartment_id = h.apartment_id
                     ORDER BY r.resident_id ASC""";
            boolean unlocked = isIdCardUnlocked(ex);
            StringBuilder sb = new StringBuilder("{\"idCardUnlocked\":").append(unlocked).append(",\"residents\":[");
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                boolean first = true;
                while (rs.next()) {
                    if (!first) sb.append(',');
                    first = false;
                    Date dob = rs.getDate("dob");
                    int hhId = rs.getInt("household_id");
                    boolean hhNull = rs.wasNull();
                    sb.append("{\"residentId\":").append(rs.getInt("resident_id"))
                            .append(",\"householdId\":").append(hhNull ? "null" : hhId)
                            .append(",\"fullName\":\"").append(esc(rs.getString("full_name"))).append('"')
                            .append(",\"dob\":\"").append(dob == null ? "" : dob.toString()).append('"')
                            .append(",\"gender\":\"").append(esc(rs.getString("gender"))).append('"')
                            .append(",\"idCard\":\"").append(esc(formatIdCardForResponse(ex, rs.getString("id_card")))).append('"')
                            .append(",\"phone\":\"").append(esc(rs.getString("phone"))).append('"')
                            .append(",\"hometown\":\"").append(esc(rs.getString("hometown"))).append('"')
                            .append(",\"occupation\":\"").append(esc(rs.getString("occupation"))).append('"')
                            .append(",\"relation\":\"").append(esc(rs.getString("relation_with_owner"))).append('"')
                            .append(",\"roomNumber\":\"").append(esc(rs.getString("room_number"))).append('"')
                            .append(",\"householdCode\":\"").append(esc(rs.getString("household_code"))).append('"')
                            .append(",\"status\":\"").append(esc(rs.getString("status"))).append("\"}");
                }
            }
            sb.append("],\"households\":[");
            String hhSql = """
                    SELECT h.household_id, h.household_code, h.status, a.room_number
                      FROM households h
                      LEFT JOIN apartments a ON a.apartment_id = h.apartment_id
                     ORDER BY CASE WHEN h.status = 'ACTIVE' THEN 0 ELSE 1 END, a.room_number, h.household_id""";
            try (PreparedStatement ps = conn.prepareStatement(hhSql);
                 ResultSet rs = ps.executeQuery()) {
                boolean first = true;
                while (rs.next()) {
                    if (!first) sb.append(',');
                    first = false;
                    sb.append("{\"householdId\":").append(rs.getInt("household_id"))
                            .append(",\"householdCode\":\"").append(esc(rs.getString("household_code"))).append('"')
                            .append(",\"status\":\"").append(esc(rs.getString("status"))).append('"')
                            .append(",\"roomNumber\":\"").append(esc(rs.getString("room_number"))).append("\"}");
                }
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleResidentsExport(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.RESIDENT_MANAGEMENT);
        if (u == null) return;
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        String keyword = q.getOrDefault("keyword", "").trim().toLowerCase();
        String statusFilter = q.getOrDefault("status", "Tất cả").trim();

        String sql = """
                SELECT r.resident_id, r.full_name, a.room_number, h.household_code, r.dob, r.gender,
                       r.relation_with_owner, r.id_card, r.phone, r.occupation, r.hometown, r.status
                  FROM residents r
                  LEFT JOIN households h ON h.household_id = r.household_id
                  LEFT JOIN apartments a ON a.apartment_id = h.apartment_id
                 ORDER BY r.resident_id ASC""";

        try (Connection conn = DbConfigHelper.openConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            byte[] xlsx;
            int exported = 0;
            try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                Sheet sheet = wb.createSheet("Danh sách Cư dân");
                org.apache.poi.ss.usermodel.Font titleFont = wb.createFont();
                titleFont.setBold(true);
                titleFont.setFontHeightInPoints((short) 13);
                org.apache.poi.ss.usermodel.CellStyle titleStyle = wb.createCellStyle();
                titleStyle.setFont(titleFont);

                Row titleRow = sheet.createRow(0);
                org.apache.poi.ss.usermodel.Cell titleCell = titleRow.createCell(0);
                titleCell.setCellValue("DANH SÁCH THÔNG TIN CƯ DÂN CHUNG CƯ BLUE MOON");
                titleCell.setCellStyle(titleStyle);

                sheet.createRow(1).createCell(0).setCellValue(
                        "Ngày xuất: " + DATE_FMT.format(LocalDate.now())
                                + "  |  Trạng thái lọc: " + statusFilter
                                + (keyword.isEmpty() ? "" : "  |  Từ khóa: " + keyword));

                org.apache.poi.ss.usermodel.Font hFont = wb.createFont();
                hFont.setBold(true);
                hFont.setColor(org.apache.poi.ss.usermodel.IndexedColors.WHITE.getIndex());
                org.apache.poi.ss.usermodel.CellStyle hStyle = wb.createCellStyle();
                hStyle.setFont(hFont);
                hStyle.setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.DARK_BLUE.getIndex());
                hStyle.setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND);

                Row header = sheet.createRow(3);
                String[] cols = {"ID", "Họ và tên", "Phòng", "Mã hộ khẩu", "Ngày sinh", "Giới tính",
                        "Quan hệ với chủ hộ", "CCCD/CMND", "Số điện thoại", "Nghề nghiệp", "Quê quán", "Trạng thái"};
                for (int i = 0; i < cols.length; i++) {
                    org.apache.poi.ss.usermodel.Cell c = header.createCell(i);
                    c.setCellValue(cols[i]);
                    c.setCellStyle(hStyle);
                }

                int rowIdx = 4;
                while (rs.next()) {
                    String st = rs.getString("status");
                    if (!"Tất cả".equals(statusFilter) && !statusFilter.equals(st)) {
                        continue;
                    }
                    String fullName = rs.getString("full_name");
                    String room = rs.getString("room_number");
                    String hhCode = rs.getString("household_code");
                    String maskedCccd = formatIdCardForResponse(ex, rs.getString("id_card"));
                    String phone = rs.getString("phone");

                    if (!keyword.isEmpty()) {
                        boolean match = containsIgnoreCase(fullName, keyword)
                                || containsIgnoreCase(room, keyword)
                                || containsIgnoreCase(maskedCccd, keyword)
                                || containsIgnoreCase(phone, keyword)
                                || containsIgnoreCase(hhCode, keyword);
                        if (!match) continue;
                    }

                    Date dob = rs.getDate("dob");
                    Row row = sheet.createRow(rowIdx++);
                    row.createCell(0).setCellValue(rs.getInt("resident_id"));
                    row.createCell(1).setCellValue(safeExcelText(fullName));
                    row.createCell(2).setCellValue(safeExcelText(room));
                    row.createCell(3).setCellValue(safeExcelText(hhCode));
                    row.createCell(4).setCellValue(dob == null ? "" : dob.toString());
                    row.createCell(5).setCellValue(safeExcelText(rs.getString("gender")));
                    row.createCell(6).setCellValue(safeExcelText(rs.getString("relation_with_owner")));
                    row.createCell(7).setCellValue(safeExcelText(maskedCccd));
                    row.createCell(8).setCellValue(safeExcelText(phone));
                    row.createCell(9).setCellValue(safeExcelText(rs.getString("occupation")));
                    row.createCell(10).setCellValue(safeExcelText(rs.getString("hometown")));
                    row.createCell(11).setCellValue(safeExcelText(st));
                    exported++;
                }
                sheet.createFreezePane(0, 4);
                for (int i = 0; i < cols.length; i++) {
                    sheet.autoSizeColumn(i);
                }
                wb.write(out);
                xlsx = out.toByteArray();
            }

            AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "EXPORT_RESIDENTS_EXCEL", "RESIDENT",
                    statusFilter, "Xuất Excel danh sách cư dân (" + exported + " bản ghi)");

            String filename = "DanhSachCuDan_" + LocalDate.now() + ".xlsx";
            ex.getResponseHeaders().set("Content-Type", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + filename + "\"");
            ex.sendResponseHeaders(200, xlsx.length);
            ex.getResponseBody().write(xlsx);
            ex.close();
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private static boolean containsIgnoreCase(String value, String needleLower) {
        return value != null && value.toLowerCase().contains(needleLower);
    }

    private static String safeExcelText(String value) {
        if (value == null) return "";
        if (!value.isEmpty()) {
            char first = value.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                return "'" + value;
            }
        }
        return value;
    }

    private void handleDemographics(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.RESIDENT_MANAGEMENT);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                Map<String, String> body = parseFlatJson(readBody(ex));
                int changeId = Integer.parseInt(body.getOrDefault("changeId", "0"));
                boolean cancelled = "true".equalsIgnoreCase(body.getOrDefault("cancelled", "false"));
                if (changeId <= 0) {
                    sendJson(ex, 400, "{\"error\":\"Mã hồ sơ không hợp lệ.\"}");
                    return;
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE demographic_changes SET is_cancelled = ? WHERE change_id = ?")) {
                    ps.setBoolean(1, cancelled);
                    ps.setInt(2, changeId);
                    ps.executeUpdate();
                }
                AuditLogDAO.record(conn, u.getUsername(), u.getRole(),
                        cancelled ? "CANCEL_DEMOGRAPHIC" : "RESTORE_DEMOGRAPHIC",
                        "DEMOGRAPHIC_CHANGE", String.valueOf(changeId),
                        (cancelled ? "Hủy bản ghi biến động #" : "Khôi phục bản ghi biến động #") + changeId);
                sendJson(ex, 200, "{\"ok\":true}");
                return;
            }

            Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
            String keyword = q.getOrDefault("keyword", "").trim().toLowerCase();
            String changeType = q.getOrDefault("changeType", "").trim();
            StringBuilder sql = new StringBuilder("""
                    SELECT dc.change_id, dc.resident_id, r.full_name AS resident_name,
                           h.household_code, a.room_number, dc.change_type,
                           dc.start_date, dc.end_date, dc.reason, dc.destination_address,
                           dc.is_cancelled, dc.created_at
                      FROM demographic_changes dc
                      JOIN residents r ON dc.resident_id = r.resident_id
                      JOIN households h ON dc.household_id = h.household_id
                      LEFT JOIN apartments a ON h.apartment_id = a.apartment_id
                     WHERE 1=1
                    """);
            List<Object> params = new ArrayList<>();
            if (!changeType.isEmpty() && !"Tất cả".equals(changeType)) {
                sql.append(" AND dc.change_type = ?");
                params.add(changeType);
            }
            if (!keyword.isEmpty()) {
                String like = "%" + keyword + "%";
                sql.append("""
                         AND (LOWER(r.full_name) LIKE ?
                              OR LOWER(COALESCE(a.room_number, '')) LIKE ?
                              OR LOWER(COALESCE(h.household_code, '')) LIKE ?
                              OR LOWER(COALESCE(dc.reason, '')) LIKE ?
                              OR LOWER(COALESCE(dc.destination_address, '')) LIKE ?)
                        """);
                for (int i = 0; i < 5; i++) params.add(like);
            }
            sql.append(" ORDER BY dc.change_id DESC");

            StringBuilder sb = new StringBuilder("{\"changes\":[");
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
                try (ResultSet rs = ps.executeQuery()) {
                    boolean first = true;
                    while (rs.next()) {
                        if (!first) sb.append(',');
                        first = false;
                        Date sd = rs.getDate("start_date");
                        Date ed = rs.getDate("end_date");
                        java.sql.Timestamp ct = rs.getTimestamp("created_at");
                        sb.append("{\"changeId\":").append(rs.getInt("change_id"))
                                .append(",\"residentId\":").append(rs.getInt("resident_id"))
                                .append(",\"residentName\":\"").append(esc(rs.getString("resident_name"))).append('"')
                                .append(",\"householdCode\":\"").append(esc(rs.getString("household_code"))).append('"')
                                .append(",\"roomNumber\":\"").append(esc(rs.getString("room_number"))).append('"')
                                .append(",\"changeType\":\"").append(esc(rs.getString("change_type"))).append('"')
                                .append(",\"startDate\":\"").append(sd == null ? "" : sd.toString()).append('"')
                                .append(",\"endDate\":\"").append(ed == null ? "" : ed.toString()).append('"')
                                .append(",\"reason\":\"").append(esc(rs.getString("reason"))).append('"')
                                .append(",\"destinationAddress\":\"").append(esc(rs.getString("destination_address"))).append('"')
                                .append(",\"cancelled\":").append(rs.getBoolean("is_cancelled"))
                                .append(",\"createdAt\":\"").append(ct == null ? "" : DT_FMT.format(ct.toLocalDateTime())).append("\"}");
                    }
                }
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleFeeTypes(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.FEE_MANAGEMENT);
        if (u == null) return;
        try {
            if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                Map<String, String> body = parseFlatJson(readBody(ex));
                String action = body.getOrDefault("action", "create").trim();

                if ("recalculate".equals(action)) {
                    int updated = feeCalculationService.recalculateAllProcessingPeriods();
                    try (Connection conn = DbConfigHelper.openConnection()) {
                        AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "RECALCULATE_PROCESSING_BILLS", "FEE_PERIOD",
                                String.valueOf(updated), "Tính lại " + updated + " hóa đơn cho các đợt thu PROCESSING");
                    }
                    sendJson(ex, 200, "{\"ok\":true,\"updatedBills\":" + updated + "}");
                    return;
                }

                if ("toggle".equals(action)) {
                    int id = Integer.parseInt(body.getOrDefault("id", "0"));
                    FeeType target = feeDAO.findAllFeeTypes().stream()
                            .filter(f -> f.getId() == id).findFirst().orElse(null);
                    if (target == null) {
                        sendJson(ex, 404, "{\"error\":\"Không tìm thấy loại phí.\"}");
                        return;
                    }
                    boolean nextActive = !target.isActive();
                    if (nextActive) feeDAO.restoreFeeType(id);
                    else feeDAO.deleteFeeType(id);
                    try (Connection conn = DbConfigHelper.openConnection()) {
                        AuditLogDAO.record(conn, u.getUsername(), u.getRole(), nextActive ? "RESTORE_FEE_TYPE" : "PAUSE_FEE_TYPE",
                                "FEE_TYPE", target.getCode(), (nextActive ? "Khôi phục " : "Tạm ngưng ") + target.getName());
                    }
                    int processingCount = feeCalculationService.findProcessingPeriods().size();
                    sendJson(ex, 200, "{\"ok\":true,\"active\":" + nextActive + ",\"processingCount\":" + processingCount + "}");
                    return;
                }

                if ("delete".equals(action)) {
                    int id = Integer.parseInt(body.getOrDefault("id", "0"));
                    FeeType target = feeDAO.findAllFeeTypes().stream()
                            .filter(f -> f.getId() == id).findFirst().orElse(null);
                    if (target == null) {
                        sendJson(ex, 404, "{\"error\":\"Không tìm thấy loại phí.\"}");
                        return;
                    }
                    if (feeDAO.isFeeTypeInUse(id)) {
                        sendJson(ex, 409, "{\"error\":\"Khoản phí \\\"" + esc(target.getName()) + "\\\" đã phát sinh trong hóa đơn. Vui lòng dùng Tạm ngưng để ngừng tính vào hóa đơn mới.\"}");
                        return;
                    }
                    feeDAO.hardDeleteFeeType(id);
                    try (Connection conn = DbConfigHelper.openConnection()) {
                        AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "DELETE_FEE_TYPE",
                                "FEE_TYPE", target.getCode(), "Xóa vĩnh viễn loại phí " + target.getName());
                    }
                    int processingCount = feeCalculationService.findProcessingPeriods().size();
                    sendJson(ex, 200, "{\"ok\":true,\"processingCount\":" + processingCount + "}");
                    return;
                }

                String code = body.getOrDefault("code", "").trim().toUpperCase(java.util.Locale.ROOT);
                String name = body.getOrDefault("name", "").trim();
                String category = body.getOrDefault("category", "Bắt buộc").trim();
                String unit = body.getOrDefault("unit", "").trim();
                String priceRaw = body.getOrDefault("unitPrice", "0").replace(",", "").trim();
                boolean mandatory = "true".equalsIgnoreCase(body.getOrDefault("mandatory", "true"));
                if (code.isEmpty() || name.isEmpty() || unit.isEmpty()) {
                    sendJson(ex, 400, "{\"error\":\"Vui lòng nhập đầy đủ Mã phí, Tên phí và Đơn vị tính.\"}");
                    return;
                }
                BigDecimal price = priceRaw.isEmpty() ? BigDecimal.ZERO : new BigDecimal(priceRaw);
                if (price.signum() < 0) {
                    sendJson(ex, 400, "{\"error\":\"Đơn giá phải lớn hơn hoặc bằng 0.\"}");
                    return;
                }

                FeeType fee = new FeeType();
                fee.setCode(code);
                fee.setName(name);
                fee.setCategory(category);
                fee.setCalculationUnit(unit);
                fee.setUnitPrice(price);
                fee.setMandatory(mandatory);

                if ("update".equals(action)) {
                    int id = Integer.parseInt(body.getOrDefault("id", "0"));
                    fee.setId(id);
                    if (feeDAO.existsFeeCode(code, id)) {
                        sendJson(ex, 409, "{\"error\":\"Mã phí \\\"" + esc(code) + "\\\" đã thuộc về khoản phí khác.\"}");
                        return;
                    }
                    feeDAO.updateFeeType(fee);
                    try (Connection conn = DbConfigHelper.openConnection()) {
                        AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "UPDATE_FEE_TYPE",
                                "FEE_TYPE", code, "Cập nhật loại phí " + name + " (" + price + " đ)");
                    }
                } else {
                    if (feeDAO.existsFeeCode(code, null)) {
                        sendJson(ex, 409, "{\"error\":\"Mã phí \\\"" + esc(code) + "\\\" đã tồn tại.\"}");
                        return;
                    }
                    feeDAO.insertFeeType(fee);
                    try (Connection conn = DbConfigHelper.openConnection()) {
                        AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "CREATE_FEE_TYPE",
                                "FEE_TYPE", code, "Thêm loại phí mới: " + name + " (" + price + " đ)");
                    }
                }
                int processingCount = feeCalculationService.findProcessingPeriods().size();
                sendJson(ex, 200, "{\"ok\":true,\"processingCount\":" + processingCount + "}");
                return;
            }

            List<FeeType> list = feeDAO.findAllFeeTypes();
            StringBuilder sb = new StringBuilder("{\"feeTypes\":[");
            for (int i = 0; i < list.size(); i++) {
                FeeType f = list.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"id\":").append(f.getId())
                        .append(",\"code\":\"").append(esc(f.getCode())).append('"')
                        .append(",\"name\":\"").append(esc(f.getName())).append('"')
                        .append(",\"category\":\"").append(esc(f.getCategory())).append('"')
                        .append(",\"unit\":\"").append(esc(f.getCalculationUnit())).append('"')
                        .append(",\"unitPrice\":").append(num(f.getUnitPrice()))
                        .append(",\"mandatory\":").append(f.isMandatory())
                        .append(",\"active\":").append(f.isActive()).append('}');
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (NumberFormatException e) {
            sendJson(ex, 400, "{\"error\":\"Đơn giá hoặc mã loại phí không hợp lệ.\"}");
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleFeePeriods(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.FEE_MANAGEMENT);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                Map<String, String> body = parseFlatJson(readBody(ex));
                String name = body.getOrDefault("name", "").trim();
                String monthRaw = body.getOrDefault("month", "").trim();
                String yearRaw = body.getOrDefault("year", "").trim();
                String dueRaw = body.getOrDefault("dueDate", "").trim();
                String status = body.getOrDefault("status", "PROCESSING").trim();
                String idStr = body.getOrDefault("id", "").trim();

                if (name.isEmpty()) {
                    sendJson(ex, 400, "{\"error\":\"Vui lòng nhập Tên đợt thu.\"}");
                    return;
                }
                int month = monthRaw.isEmpty() ? LocalDate.now().getMonthValue() : Integer.parseInt(monthRaw);
                int year = yearRaw.isEmpty() ? LocalDate.now().getYear() : Integer.parseInt(yearRaw);
                if (month < 1 || month > 12 || year < 2000) {
                    sendJson(ex, 400, "{\"error\":\"Tháng phải từ 1–12 và Năm phải >= 2000.\"}");
                    return;
                }
                LocalDate due = dueRaw.isEmpty() ? LocalDate.now().plusDays(15) : LocalDate.parse(dueRaw);
                if (status.isEmpty()) status = "PROCESSING";

                int savedId;
                try {
                    if (idStr.isEmpty()) {
                        String sql = "INSERT INTO fee_periods (month, year, period_name, due_date, status) VALUES (?, ?, ?, ?, ?) RETURNING fee_period_id";
                        try (PreparedStatement ps = conn.prepareStatement(sql)) {
                            ps.setInt(1, month);
                            ps.setInt(2, year);
                            ps.setString(3, name);
                            ps.setDate(4, Date.valueOf(due));
                            ps.setString(5, status);
                            try (ResultSet rs = ps.executeQuery()) {
                                rs.next();
                                savedId = rs.getInt(1);
                            }
                        }
                        AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "CREATE_FEE_PERIOD", "FEE_PERIOD",
                                String.valueOf(savedId), "Tạo đợt thu mới: " + name + " (" + month + "/" + year + ")");
                    } else {
                        savedId = Integer.parseInt(idStr);
                        String sql = "UPDATE fee_periods SET month=?, year=?, period_name=?, due_date=?, status=? WHERE fee_period_id=?";
                        try (PreparedStatement ps = conn.prepareStatement(sql)) {
                            ps.setInt(1, month);
                            ps.setInt(2, year);
                            ps.setString(3, name);
                            ps.setDate(4, Date.valueOf(due));
                            ps.setString(5, status);
                            ps.setInt(6, savedId);
                            ps.executeUpdate();
                        }
                        AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "UPDATE_FEE_PERIOD", "FEE_PERIOD",
                                String.valueOf(savedId), "Cập nhật đợt thu: " + name);
                    }
                } catch (SQLException sqlEx) {
                    if ("23505".equals(sqlEx.getSQLState())) {
                        sendJson(ex, 409, "{\"error\":\"Đợt thu Tháng " + month + "/" + year + " đã tồn tại.\"}");
                        return;
                    }
                    throw sqlEx;
                }
                sendJson(ex, 200, "{\"ok\":true,\"id\":" + savedId + "}");
                return;
            }
            String sql = "SELECT fee_period_id, month, year, period_name, due_date, status FROM fee_periods ORDER BY year DESC, month DESC";
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                StringBuilder sb = new StringBuilder("{\"periods\":[");
                boolean first = true;
                while (rs.next()) {
                    if (!first) sb.append(',');
                    first = false;
                    Date d = rs.getDate("due_date");
                    sb.append("{\"id\":").append(rs.getInt("fee_period_id"))
                            .append(",\"month\":").append(rs.getInt("month"))
                            .append(",\"year\":").append(rs.getInt("year"))
                            .append(",\"name\":\"").append(esc(rs.getString("period_name"))).append('"')
                            .append(",\"dueDate\":\"").append(d == null ? "" : d.toString()).append('"')
                            .append(",\"status\":\"").append(esc(rs.getString("status"))).append("\"}");
                }
                sb.append("]}");
                sendJson(ex, 200, sb.toString());
            }
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleFeePeriodStatus(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        User u = requireFeature(ex, Feature.FEE_MANAGEMENT);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection();
             PreparedStatement ps = conn.prepareStatement("UPDATE fee_periods SET status = ? WHERE fee_period_id = ?")) {
            Map<String, String> body = parseFlatJson(readBody(ex));
            ps.setString(1, body.getOrDefault("status", "OPEN"));
            ps.setInt(2, Integer.parseInt(body.getOrDefault("id", "0")));
            ps.executeUpdate();
            sendJson(ex, 200, "{\"ok\":true}");
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleBillingList(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.FEE_MANAGEMENT);
        if (u == null) return;
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        int reqPeriodId = 0;
        try {
            if (!q.getOrDefault("periodId", "").isBlank()) {
                reqPeriodId = Integer.parseInt(q.get("periodId").trim());
            }
        } catch (NumberFormatException ignored) {}
        try {
            feeCalculationService.autoCloseExpiredPeriods();
            List<FeePeriod> periods = feeDAO.findAllPeriods();
            int selId = reqPeriodId;
            FeePeriod selected = periods.stream()
                    .filter(p -> p.getId() == selId)
                    .findFirst()
                    .orElse(periods.isEmpty() ? null : periods.get(0));
            List<BillRow> rows = selected == null ? List.of() : billDAO.findByPeriod(selected.getId());

            StringBuilder sb = new StringBuilder("{\"selectedPeriodId\":");
            sb.append(selected == null ? "null" : selected.getId()).append(",\"periods\":[");
            for (int i = 0; i < periods.size(); i++) {
                FeePeriod p = periods.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"id\":").append(p.getId())
                        .append(",\"month\":").append(p.getMonth())
                        .append(",\"year\":").append(p.getYear())
                        .append(",\"name\":\"").append(esc(p.getName())).append('"')
                        .append(",\"dueDate\":\"").append(p.getDueDate() == null ? "" : p.getDueDate().toString()).append('"')
                        .append(",\"status\":\"").append(esc(p.getStatus())).append("\"}");
            }
            sb.append("],\"rows\":[");
            for (int i = 0; i < rows.size(); i++) {
                BillRow r = rows.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"billId\":").append(r.billId())
                        .append(",\"roomNumber\":\"").append(esc(r.roomNumber())).append('"')
                        .append(",\"ownerName\":\"").append(esc(r.ownerName())).append('"')
                        .append(",\"area\":").append(num(r.area()))
                        .append(",\"motorbikes\":").append(r.motorbikes())
                        .append(",\"cars\":").append(r.cars())
                        .append(",\"managementFee\":").append(num(r.managementFee()))
                        .append(",\"serviceFee\":").append(num(r.serviceFee()))
                        .append(",\"total\":").append(num(r.total()))
                        .append(",\"status\":\"").append(esc(r.status())).append("\"}");
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleBillingGenerate(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        User u = requireFeature(ex, Feature.FEE_MANAGEMENT);
        if (u == null) return;
        try {
            Map<String, String> body = parseFlatJson(readBody(ex));
            int periodId = Integer.parseInt(body.getOrDefault("periodId", "0"));
            FeePeriod period = feeDAO.findAllPeriods().stream()
                    .filter(p -> p.getId() == periodId)
                    .findFirst().orElse(null);
            if (period == null) {
                sendJson(ex, 404, "{\"error\":\"Không tìm thấy đợt thu phí.\"}");
                return;
            }
            int created = feeCalculationService.generateBills(period);
            try (Connection conn = DbConfigHelper.openConnection()) {
                AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "GENERATE_BILLING_LIST", "FEE_PERIOD",
                        String.valueOf(period.getId()), "Lập bảng kê Web Admin (" + created + " hóa đơn) cho " + period.getName());
            }
            sendJson(ex, 200, "{\"ok\":true,\"created\":" + created + ",\"status\":\"" + esc(period.getStatus()) + "\"}");
        } catch (IllegalStateException | NumberFormatException e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleBillingExport(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.FEE_MANAGEMENT);
        if (u == null) return;
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        int periodId;
        try {
            periodId = Integer.parseInt(q.getOrDefault("periodId", "0"));
        } catch (NumberFormatException e) {
            sendJson(ex, 400, "{\"error\":\"Mã đợt thu không hợp lệ.\"}");
            return;
        }
        String keyword = q.getOrDefault("keyword", "").trim().toLowerCase();
        try {
            FeePeriod period = feeDAO.findAllPeriods().stream()
                    .filter(p -> p.getId() == periodId)
                    .findFirst().orElse(null);
            if (period == null) {
                sendJson(ex, 404, "{\"error\":\"Không tìm thấy đợt thu phí.\"}");
                return;
            }
            List<BillRow> rows = billDAO.findByPeriod(periodId).stream()
                    .filter(r -> keyword.isEmpty()
                            || (r.roomNumber() != null && r.roomNumber().toLowerCase().contains(keyword))
                            || (r.ownerName() != null && r.ownerName().toLowerCase().contains(keyword)))
                    .toList();

            byte[] xlsx;
            try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                Sheet sheet = wb.createSheet("Bảng kê thu tiền");
                sheet.createRow(0).createCell(0).setCellValue("BẢNG KÊ THU TIỀN - " + period.getName());
                Row header = sheet.createRow(2);
                String[] cols = {"Căn hộ", "Chủ hộ", "Diện tích (m2)", "Xe máy", "Ô tô",
                        "Tiền quản lý", "Tiền dịch vụ", "Tổng phải nộp", "Trạng thái"};
                for (int i = 0; i < cols.length; i++) {
                    header.createCell(i).setCellValue(cols[i]);
                }
                int idx = 3;
                for (BillRow r : rows) {
                    Row row = sheet.createRow(idx++);
                    row.createCell(0).setCellValue(r.roomNumber() == null ? "" : r.roomNumber());
                    row.createCell(1).setCellValue(r.ownerName() == null ? "" : r.ownerName());
                    row.createCell(2).setCellValue(r.area() == null ? 0.0 : r.area().doubleValue());
                    row.createCell(3).setCellValue(r.motorbikes());
                    row.createCell(4).setCellValue(r.cars());
                    row.createCell(5).setCellValue(r.managementFee() == null ? 0.0 : r.managementFee().doubleValue());
                    row.createCell(6).setCellValue(r.serviceFee() == null ? 0.0 : r.serviceFee().doubleValue());
                    row.createCell(7).setCellValue(r.total() == null ? 0.0 : r.total().doubleValue());
                    row.createCell(8).setCellValue(r.status() == null ? "" : r.status());
                }
                for (int i = 0; i < cols.length; i++) {
                    sheet.autoSizeColumn(i);
                }
                wb.write(out);
                xlsx = out.toByteArray();
            }

            String filename = String.format("bang-ke-%02d-%d.xlsx", period.getMonth(), period.getYear());
            ex.getResponseHeaders().set("Content-Type", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + filename + "\"");
            ex.sendResponseHeaders(200, xlsx.length);
            ex.getResponseBody().write(xlsx);
            ex.close();
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleOperations(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.OPERATIONS_HUB);
        if (u == null) return;
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        String fbStatus = q.getOrDefault("feedbackStatus", "Tất cả");
        String auditKey = q.getOrDefault("auditKeyword", "");
        String accKey = q.getOrDefault("accountKeyword", "");
        try (Connection conn = DbConfigHelper.openConnection()) {
            List<ResidentFeedback> fbs = operationsDAO.findFeedbacks(conn, fbStatus);
            List<UtilityBooking> bks = operationsDAO.findBookings(conn);
            List<MaintenanceTask> mts = operationsDAO.findMaintenanceTasks(conn);
            List<BuildingAnnouncement> anns = operationsDAO.findAnnouncements(conn);
            List<AuditLog> logs = auditLogDAO.findRecent(conn, auditKey, 100);
            List<ResidentAccount> resAccs = residentAccountDAO.findAll(conn, accKey);
            List<FloorApartmentCard> apts = operationsDAO.getFloorMap(conn);

            StringBuilder sb = new StringBuilder("{\"feedbacks\":[");
            for (int i = 0; i < fbs.size(); i++) {
                ResidentFeedback f = fbs.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"feedbackId\":").append(f.feedbackId())
                        .append(",\"code\":\"").append(esc(f.ticketCode())).append('"')
                        .append(",\"room\":\"").append(esc(f.roomNumber())).append('"')
                        .append(",\"residentName\":\"").append(esc(f.residentName())).append('"')
                        .append(",\"category\":\"").append(esc(f.category())).append('"')
                        .append(",\"title\":\"").append(esc(f.title())).append('"')
                        .append(",\"description\":\"").append(esc(f.description())).append('"')
                        .append(",\"priority\":\"").append(esc(f.priority())).append('"')
                        .append(",\"status\":\"").append(esc(f.status())).append('"')
                        .append(",\"staff\":\"").append(esc(f.assignedStaff())).append('"')
                        .append(",\"note\":\"").append(esc(f.resolutionNote())).append("\"}");
            }
            sb.append("],\"bookings\":[");
            for (int i = 0; i < bks.size(); i++) {
                UtilityBooking b = bks.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"bookingId\":").append(b.bookingId())
                        .append(",\"code\":\"").append(esc(b.bookingCode())).append('"')
                        .append(",\"room\":\"").append(esc(b.roomNumber())).append('"')
                        .append(",\"residentName\":\"").append(esc(b.residentName())).append('"')
                        .append(",\"facility\":\"").append(esc(b.facilityName())).append('"')
                        .append(",\"date\":\"").append(b.bookingDate() == null ? "" : DATE_FMT.format(b.bookingDate())).append('"')
                        .append(",\"slot\":\"").append(esc(b.timeSlot())).append('"')
                        .append(",\"status\":\"").append(esc(b.status())).append('"')
                        .append(",\"notes\":\"").append(esc(b.notes())).append("\"}");
            }
            sb.append("],\"maintenance\":[");
            for (int i = 0; i < mts.size(); i++) {
                MaintenanceTask m = mts.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"taskId\":").append(m.taskId())
                        .append(",\"name\":\"").append(esc(m.equipmentName())).append('"')
                        .append(",\"group\":\"").append(esc(m.systemGroup())).append('"')
                        .append(",\"cycle\":\"").append(esc(m.scheduleCycle())).append('"')
                        .append(",\"dueDate\":\"").append(m.nextDueDate() == null ? "" : DATE_FMT.format(m.nextDueDate())).append('"')
                        .append(",\"estimatedCost\":").append(num(m.estimatedCost()))
                        .append(",\"assignee\":\"").append(esc(m.assignee())).append('"')
                        .append(",\"status\":\"").append(esc(m.status())).append("\"}");
            }
            sb.append("],\"announcements\":[");
            for (int i = 0; i < anns.size(); i++) {
                BuildingAnnouncement a = anns.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"id\":").append(a.announcementId())
                        .append(",\"title\":\"").append(esc(a.title())).append('"')
                        .append(",\"category\":\"").append(esc(a.category())).append('"')
                        .append(",\"content\":\"").append(esc(a.content())).append('"')
                        .append(",\"pinned\":").append(a.pinned())
                        .append(",\"publishedBy\":\"").append(esc(a.publishedBy())).append('"')
                        .append(",\"publishedAt\":\"").append(a.publishedAt() == null ? "" : DT_FMT.format(a.publishedAt())).append("\"}");
            }
            sb.append("],\"auditLogs\":[");
            for (int i = 0; i < logs.size(); i++) {
                AuditLog l = logs.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"logId\":").append(l.logId())
                        .append(",\"createdAt\":\"").append(l.createdAt() == null ? "" : DT_FMT.format(l.createdAt())).append('"')
                        .append(",\"actor\":\"").append(esc(l.actorUsername() + " (" + l.actorRole() + ")")).append('"')
                        .append(",\"action\":\"").append(esc(l.actionType())).append('"')
                        .append(",\"detail\":\"").append(esc(l.detail())).append("\"}");
            }
            sb.append("],\"residentAccounts\":[");
            for (int i = 0; i < resAccs.size(); i++) {
                ResidentAccount r = resAccs.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"accountId\":").append(r.accountId())
                        .append(",\"apartmentId\":").append(r.apartmentId())
                        .append(",\"room\":\"").append(esc(r.roomNumber())).append('"')
                        .append(",\"username\":\"").append(esc(r.username())).append('"')
                        .append(",\"fullName\":\"").append(esc(r.fullName())).append('"')
                        .append(",\"phone\":\"").append(esc(r.phone())).append('"')
                        .append(",\"status\":\"").append(esc(r.status())).append("\"}");
            }
            sb.append("],\"apartments\":[");
            for (int i = 0; i < apts.size(); i++) {
                FloorApartmentCard a = apts.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"apartmentId\":").append(a.apartmentId())
                        .append(",\"room\":\"").append(esc(a.roomNumber())).append('"')
                        .append(",\"ownerName\":\"").append(esc(a.ownerName())).append("\"}");
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleOperationFeedback(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        User u = requireFeature(ex, Feature.OPERATIONS_HUB);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            Map<String, String> body = parseFlatJson(readBody(ex));
            int feedbackId = Integer.parseInt(body.getOrDefault("feedbackId", "0"));
            String status = body.getOrDefault("status", "Đang xử lý").trim();
            String staff = body.getOrDefault("staff", "").trim();
            String note = body.getOrDefault("note", "").trim();
            String code = body.getOrDefault("code", String.valueOf(feedbackId)).trim();
            if (feedbackId <= 0) {
                sendJson(ex, 400, "{\"error\":\"Thiếu mã phiếu phản ánh.\"}");
                return;
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE resident_feedbacks SET status = ?, assigned_staff = ?, resolution_note = ?, updated_at = CURRENT_TIMESTAMP WHERE feedback_id = ?")) {
                ps.setString(1, status);
                ps.setString(2, staff);
                ps.setString(3, note);
                ps.setInt(4, feedbackId);
                ps.executeUpdate();
            }
            AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "UPDATE_FEEDBACK", "FEEDBACK",
                    code, "Cập nhật " + code + " -> " + status);
            sendJson(ex, 200, "{\"ok\":true}");
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleOperationBooking(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        User u = requireFeature(ex, Feature.OPERATIONS_HUB);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            Map<String, String> body = parseFlatJson(readBody(ex));
            int bookingId = Integer.parseInt(body.getOrDefault("bookingId", "0"));
            String status = body.getOrDefault("status", "").trim();
            String code = body.getOrDefault("code", String.valueOf(bookingId)).trim();
            if (bookingId <= 0 || (!"APPROVED".equals(status) && !"REJECTED".equals(status))) {
                sendJson(ex, 400, "{\"error\":\"Yêu cầu duyệt lịch tiện ích không hợp lệ.\"}");
                return;
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE utility_bookings SET status = ? WHERE booking_id = ?")) {
                ps.setString(1, status);
                ps.setInt(2, bookingId);
                ps.executeUpdate();
            }
            AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "BOOKING_" + status, "UTILITY_BOOKING",
                    code, "Cập nhật lịch tiện ích " + code + " -> " + status);
            sendJson(ex, 200, "{\"ok\":true}");
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleOperationMaintenance(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        User u = requireFeature(ex, Feature.OPERATIONS_HUB);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            Map<String, String> body = parseFlatJson(readBody(ex));
            String action = body.getOrDefault("action", "create").trim();
            if ("status".equals(action)) {
                int taskId = Integer.parseInt(body.getOrDefault("taskId", "0"));
                String status = body.getOrDefault("status", "").trim();
                String name = body.getOrDefault("name", String.valueOf(taskId)).trim();
                if (taskId <= 0 || status.isEmpty()) {
                    sendJson(ex, 400, "{\"error\":\"Thiếu thông tin hạng mục bảo trì.\"}");
                    return;
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE maintenance_tasks SET status = ? WHERE task_id = ?")) {
                    ps.setString(1, status);
                    ps.setInt(2, taskId);
                    ps.executeUpdate();
                }
                AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "UPDATE_MAINTENANCE", "CMMS",
                        String.valueOf(taskId), name + " -> " + status);
                sendJson(ex, 200, "{\"ok\":true}");
                return;
            }
            String equipmentName = body.getOrDefault("equipmentName", "").trim();
            String systemGroup = body.getOrDefault("systemGroup", "Thang máy").trim();
            String scheduleCycle = body.getOrDefault("scheduleCycle", "Hàng tháng").trim();
            String dueStr = body.getOrDefault("dueDate", "").trim();
            if (equipmentName.isEmpty() || dueStr.isEmpty()) {
                sendJson(ex, 400, "{\"error\":\"Hãy nhập tên thiết bị và ngày bảo trì.\"}");
                return;
            }
            LocalDate dueDate = LocalDate.parse(dueStr);
            BigDecimal cost = new BigDecimal(body.getOrDefault("estimatedCost", "0").replace(",", "").trim());
            String assignee = body.getOrDefault("assignee", "").trim();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO maintenance_tasks (equipment_name, system_group, schedule_cycle, next_due_date, estimated_cost, assignee, status, notes) VALUES (?, ?, ?, ?, ?, ?, 'Sắp tới', '')")) {
                ps.setString(1, equipmentName);
                ps.setString(2, systemGroup);
                ps.setString(3, scheduleCycle);
                ps.setDate(4, Date.valueOf(dueDate));
                ps.setBigDecimal(5, cost);
                ps.setString(6, assignee);
                ps.executeUpdate();
            }
            AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "ADD_MAINTENANCE", "CMMS",
                    equipmentName, "Lên lịch bảo trì " + equipmentName + " hạn " + dueDate);
            sendJson(ex, 201, "{\"ok\":true}");
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleOperationAnnouncement(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        User u = requireFeature(ex, Feature.OPERATIONS_HUB);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            Map<String, String> body = parseFlatJson(readBody(ex));
            String title = body.getOrDefault("title", "").trim();
            String category = body.getOrDefault("category", "Thu phí").trim();
            String content = body.getOrDefault("content", "").trim();
            boolean pinned = "true".equalsIgnoreCase(body.getOrDefault("pinned", "false"));
            if (title.isEmpty() || content.isEmpty()) {
                sendJson(ex, 400, "{\"error\":\"Hãy nhập tiêu đề và nội dung thông báo.\"}");
                return;
            }
            String pubBy = u.getFullName() != null && !u.getFullName().isBlank() ? u.getFullName() : "Ban quản lý";
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO building_announcements (title, category, content, is_pinned, published_by) VALUES (?, ?, ?, ?, ?)")) {
                ps.setString(1, title);
                ps.setString(2, category);
                ps.setString(3, content);
                ps.setBoolean(4, pinned);
                ps.setString(5, pubBy);
                ps.executeUpdate();
            }
            AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "PUBLISH_ANNOUNCEMENT", "ANNOUNCEMENT",
                    title, "Đăng thông báo lên Cổng Cư Dân");
            sendJson(ex, 201, "{\"ok\":true}");
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleOperationResidentAccount(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        User u = requireFeature(ex, Feature.OPERATIONS_HUB);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            Map<String, String> body = parseFlatJson(readBody(ex));
            String action = body.getOrDefault("action", "create").trim();
            if ("reset-password".equals(action)) {
                int accountId = Integer.parseInt(body.getOrDefault("accountId", "0"));
                String username = body.getOrDefault("username", "").trim();
                if (accountId <= 0) {
                    sendJson(ex, 400, "{\"error\":\"Chưa chọn tài khoản cư dân.\"}");
                    return;
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE resident_accounts SET password_hash = ? WHERE account_id = ?")) {
                    ps.setString(1, PasswordUtils.hashPassword("123456"));
                    ps.setInt(2, accountId);
                    ps.executeUpdate();
                }
                AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "RESET_RESIDENT_PASSWORD", "RESIDENT_ACCOUNT",
                        username, "Đặt lại mật khẩu mặc định cho tài khoản " + username);
                sendJson(ex, 200, "{\"ok\":true}");
                return;
            }
            if ("toggle-status".equals(action)) {
                int accountId = Integer.parseInt(body.getOrDefault("accountId", "0"));
                String username = body.getOrDefault("username", "").trim();
                String next = body.getOrDefault("status", "ACTIVE").trim();
                if (accountId <= 0) {
                    sendJson(ex, 400, "{\"error\":\"Chưa chọn tài khoản cư dân.\"}");
                    return;
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE resident_accounts SET status = ? WHERE account_id = ?")) {
                    ps.setString(1, next);
                    ps.setInt(2, accountId);
                    ps.executeUpdate();
                }
                AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "TOGGLE_RESIDENT_ACCOUNT", "RESIDENT_ACCOUNT",
                        username, "Chuyển trạng thái " + username + " -> " + next);
                sendJson(ex, 200, "{\"ok\":true}");
                return;
            }
            int apartmentId = Integer.parseInt(body.getOrDefault("apartmentId", "0"));
            String username = body.getOrDefault("username", "").trim().toLowerCase();
            String password = body.getOrDefault("password", "123456");
            String fullName = body.getOrDefault("fullName", "").trim();
            String phone = body.getOrDefault("phone", "").trim();
            if (apartmentId <= 0 || username.isEmpty() || password.length() < 4) {
                sendJson(ex, 400, "{\"error\":\"Tên đăng nhập không được trống và mật khẩu tối thiểu 4 ký tự.\"}");
                return;
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO resident_accounts (apartment_id, username, password_hash, full_name, phone, status) VALUES (?, ?, ?, ?, ?, 'ACTIVE')")) {
                ps.setInt(1, apartmentId);
                ps.setString(2, username);
                ps.setString(3, PasswordUtils.hashPassword(password));
                ps.setString(4, fullName.isEmpty() ? username : fullName);
                ps.setString(5, phone);
                ps.executeUpdate();
            }
            AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "CREATE_RESIDENT_ACCOUNT", "RESIDENT_ACCOUNT",
                    username, "Cấp tài khoản Cổng Cư Dân: " + username);
            sendJson(ex, 201, "{\"ok\":true}");
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleUsers(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.USER_MANAGEMENT);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                Map<String, String> body = parseFlatJson(readBody(ex));
                String action = body.getOrDefault("action", "").trim();
                if ("create".equals(action)) {
                    String username = body.getOrDefault("username", "").trim();
                    String password = body.getOrDefault("password", "");
                    String fullName = body.getOrDefault("fullName", "").trim();
                    String role = body.getOrDefault("role", "").trim();
                    if (!username.matches("^[A-Za-z0-9_.]{3,50}$")) {
                        sendJson(ex, 400, "{\"error\":\"Tên đăng nhập gồm 3-50 ký tự: chữ, số, dấu gạch dưới hoặc dấu chấm.\"}");
                        return;
                    }
                    if (password.length() < 6) {
                        sendJson(ex, 400, "{\"error\":\"Mật khẩu phải có ít nhất 6 ký tự.\"}");
                        return;
                    }
                    if (fullName.isEmpty() || fullName.length() > 100) {
                        sendJson(ex, 400, "{\"error\":\"Họ tên không được để trống và tối đa 100 ký tự.\"}");
                        return;
                    }
                    if (!User.ROLE_ADMIN.equals(role) && !User.ROLE_ACCOUNTANT.equals(role)
                            && !User.ROLE_MANAGER.equals(role)) {
                        sendJson(ex, 400, "{\"error\":\"Vai trò không hợp lệ.\"}");
                        return;
                    }
                    if (findUserByUsername(conn, username).isPresent()) {
                        sendJson(ex, 409, "{\"error\":\"Tên đăng nhập \\\"" + esc(username) + "\\\" đã tồn tại.\"}");
                        return;
                    }
                    int newId;
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO users (username, password_hash, full_name, role, status) VALUES (?, ?, ?, ?, 'ACTIVE') RETURNING user_id")) {
                        ps.setString(1, username);
                        ps.setString(2, PasswordUtils.hashPassword(password));
                        ps.setString(3, fullName);
                        ps.setString(4, role);
                        try (ResultSet rs = ps.executeQuery()) {
                            rs.next();
                            newId = rs.getInt(1);
                        }
                    } catch (SQLException sqlEx) {
                        if ("23505".equals(sqlEx.getSQLState())) {
                            sendJson(ex, 409, "{\"error\":\"Tên đăng nhập \\\"" + esc(username) + "\\\" đã tồn tại.\"}");
                            return;
                        }
                        throw sqlEx;
                    }
                    AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "CREATE_USER", "USER",
                            username, "Tạo tài khoản mới: " + username + " (" + PermissionUtils.roleDisplayName(role) + ")");
                    sendJson(ex, 201, "{\"ok\":true,\"userId\":" + newId + "}");
                    return;
                }

                int targetId = Integer.parseInt(body.getOrDefault("userId", "0"));
                if (targetId <= 0) {
                    sendJson(ex, 400, "{\"error\":\"Mã tài khoản không hợp lệ.\"}");
                    return;
                }
                User target = findUserById(conn, targetId).orElse(null);
                if (target == null) {
                    sendJson(ex, 404, "{\"error\":\"Không tìm thấy tài khoản.\"}");
                    return;
                }

                if ("change-role".equals(action)) {
                    String newRole = body.getOrDefault("role", "").trim();
                    if (!User.ROLE_ADMIN.equals(newRole) && !User.ROLE_ACCOUNTANT.equals(newRole)
                            && !User.ROLE_MANAGER.equals(newRole)) {
                        sendJson(ex, 400, "{\"error\":\"Vai trò không hợp lệ.\"}");
                        return;
                    }
                    if (targetId == u.getUserId()) {
                        sendJson(ex, 400, "{\"error\":\"Không thể đổi quyền của chính tài khoản đang đăng nhập.\"}");
                        return;
                    }
                    if (newRole.equals(target.getRole())) {
                        sendJson(ex, 400, "{\"error\":\"Tài khoản đã có quyền này.\"}");
                        return;
                    }
                    if (!User.ROLE_ADMIN.equals(newRole)
                            && User.ROLE_ADMIN.equals(target.getRole())
                            && User.STATUS_ACTIVE.equals(target.getStatus())
                            && countActiveAdmins(conn) <= 1) {
                        sendJson(ex, 400, "{\"error\":\"Không thể hạ quyền quản trị viên đang hoạt động cuối cùng.\"}");
                        return;
                    }
                    try (PreparedStatement ps = conn.prepareStatement("UPDATE users SET role = ? WHERE user_id = ?")) {
                        ps.setString(1, newRole);
                        ps.setInt(2, targetId);
                        ps.executeUpdate();
                    }
                    sessions.values().forEach(s -> {
                        if (s.getUserId() == targetId) s.setRole(newRole);
                    });
                    AuditLogDAO.record(conn, u.getUsername(), u.getRole(), "CHANGE_USER_ROLE", "USER",
                            target.getUsername(), "Đổi quyền thành " + PermissionUtils.roleDisplayName(newRole));
                    sendJson(ex, 200, "{\"ok\":true}");
                    return;
                }

                if ("toggle-lock".equals(action)) {
                    boolean locking = User.STATUS_ACTIVE.equals(target.getStatus());
                    if (locking) {
                        if (targetId == u.getUserId()) {
                            sendJson(ex, 400, "{\"error\":\"Không thể khóa chính tài khoản đang đăng nhập.\"}");
                            return;
                        }
                        if (User.ROLE_ADMIN.equals(target.getRole()) && countActiveAdmins(conn) <= 1) {
                            sendJson(ex, 400, "{\"error\":\"Không thể khóa quản trị viên đang hoạt động cuối cùng.\"}");
                            return;
                        }
                    }
                    String nextStatus = locking ? User.STATUS_LOCKED : User.STATUS_ACTIVE;
                    try (PreparedStatement ps = conn.prepareStatement("UPDATE users SET status = ? WHERE user_id = ?")) {
                        ps.setString(1, nextStatus);
                        ps.setInt(2, targetId);
                        ps.executeUpdate();
                    }
                    if (locking) {
                        sessions.entrySet().removeIf(e -> {
                            boolean match = e.getValue().getUserId() == targetId;
                            if (match) unlockedIdCardTokens.remove(e.getKey());
                            return match;
                        });
                    }
                    AuditLogDAO.record(conn, u.getUsername(), u.getRole(),
                            locking ? "LOCK_USER" : "UNLOCK_USER", "USER",
                            target.getUsername(), (locking ? "Khóa" : "Mở khóa") + " tài khoản " + target.getUsername());
                    sendJson(ex, 200, "{\"ok\":true,\"status\":\"" + nextStatus + "\"}");
                    return;
                }

                sendJson(ex, 400, "{\"error\":\"Hành động không hợp lệ.\"}");
                return;
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT user_id, username, full_name, role, status, created_at FROM users ORDER BY user_id ASC");
                 ResultSet rs = ps.executeQuery()) {
                StringBuilder sb = new StringBuilder("{\"currentUserId\":").append(u.getUserId()).append(",\"users\":[");
                boolean first = true;
                while (rs.next()) {
                    if (!first) sb.append(',');
                    first = false;
                    int uid = rs.getInt("user_id");
                    String role = rs.getString("role");
                    String status = rs.getString("status");
                    java.sql.Timestamp ts = rs.getTimestamp("created_at");
                    sb.append("{\"userId\":").append(uid)
                            .append(",\"username\":\"").append(esc(rs.getString("username"))).append('"')
                            .append(",\"fullName\":\"").append(esc(rs.getString("full_name"))).append('"')
                            .append(",\"role\":\"").append(esc(role)).append('"')
                            .append(",\"roleDisplay\":\"").append(esc(PermissionUtils.roleDisplayName(role))).append('"')
                            .append(",\"status\":\"").append(esc(status)).append('"')
                            .append(",\"statusDisplay\":\"").append(esc(PermissionUtils.statusDisplayName(status))).append('"')
                            .append(",\"createdAt\":\"").append(ts == null ? "" : esc(DT_FMT.format(ts.toLocalDateTime()))).append('"')
                            .append(",\"isSelf\":").append(uid == u.getUserId()).append('}');
                }
                sb.append("]}");
                sendJson(ex, 200, sb.toString());
            }
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private Optional<User> findUserById(Connection conn, int userId) throws SQLException {
        String sql = "SELECT user_id, username, password_hash, full_name, role, status FROM users WHERE user_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                User u = new User();
                u.setUserId(rs.getInt("user_id"));
                u.setUsername(rs.getString("username"));
                u.setPasswordHash(rs.getString("password_hash"));
                u.setFullName(rs.getString("full_name"));
                u.setRole(rs.getString("role"));
                u.setStatus(rs.getString("status"));
                return Optional.of(u);
            }
        }
    }

    private int countActiveAdmins(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE'");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private User requireAuth(HttpExchange ex) throws IOException {
        String token = extractToken(ex);
        User u = token == null ? null : sessions.get(token);
        if (u == null) {
            sendJson(ex, 401, "{\"error\":\"Phiên đăng nhập hết hạn.\"}");
            return null;
        }
        return u;
    }

    private User requireFeature(HttpExchange ex, Feature f) throws IOException {
        User u = requireAuth(ex);
        if (u == null) return null;
        if (!PermissionUtils.canAccess(u, f)) {
            sendJson(ex, 403, "{\"error\":\"Không có quyền truy cập chức năng này.\"}");
            return null;
        }
        return u;
    }

    private Optional<User> findUserByUsername(Connection conn, String username) throws SQLException {
        String sql = "SELECT user_id, username, password_hash, full_name, role, status FROM users WHERE username = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                User u = new User();
                u.setUserId(rs.getInt("user_id"));
                u.setUsername(rs.getString("username"));
                u.setPasswordHash(rs.getString("password_hash"));
                u.setFullName(rs.getString("full_name"));
                u.setRole(rs.getString("role"));
                u.setStatus(rs.getString("status"));
                return Optional.of(u);
            }
        }
    }

    private static String userJson(User u) {
        StringBuilder features = new StringBuilder("[");
        Feature[] all = Feature.values();
        boolean first = true;
        for (Feature f : all) {
            if (PermissionUtils.canAccess(u, f)) {
                if (!first) features.append(',');
                first = false;
                features.append('"').append(f.name()).append('"');
            }
        }
        features.append(']');
        return "{\"userId\":" + u.getUserId()
                + ",\"username\":\"" + esc(u.getUsername()) + '"'
                + ",\"fullName\":\"" + esc(u.getFullName()) + '"'
                + ",\"role\":\"" + esc(u.getRole()) + '"'
                + ",\"roleDisplay\":\"" + esc(PermissionUtils.roleDisplayName(u.getRole())) + '"'
                + ",\"features\":" + features + '}';
    }

    private static String extractToken(HttpExchange ex) {
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7).trim();
        }
        String cookie = ex.getRequestHeaders().getFirst("Cookie");
        if (cookie != null) {
            for (String part : cookie.split(";")) {
                String[] kv = part.trim().split("=", 2);
                if (kv.length == 2 && COOKIE_NAME.equals(kv[0].trim())) {
                    return kv[1].trim();
                }
            }
        }
        return null;
    }

    private static String generateToken() {
        byte[] buf = new byte[24];
        RANDOM.nextBytes(buf);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
    }

    private static String readBody(HttpExchange ex) throws IOException {
        return new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> map = new HashMap<>();
        if (raw == null || raw.isBlank()) return map;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                map.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
            }
        }
        return map;
    }

    private static Map<String, String> parseFlatJson(String json) {
        Map<String, String> map = new HashMap<>();
        if (json == null) return map;
        String s = json.trim();
        if (s.startsWith("{")) s = s.substring(1);
        if (s.endsWith("}")) s = s.substring(0, s.length() - 1);
        int i = 0;
        while (i < s.length()) {
            while (i < s.length() && (s.charAt(i) == ' ' || s.charAt(i) == ',' || s.charAt(i) == '\n' || s.charAt(i) == '\r')) i++;
            if (i >= s.length() || s.charAt(i) != '"') break;
            int kEnd = s.indexOf('"', i + 1);
            if (kEnd < 0) break;
            String key = s.substring(i + 1, kEnd);
            int colon = s.indexOf(':', kEnd + 1);
            if (colon < 0) break;
            int vStart = colon + 1;
            while (vStart < s.length() && s.charAt(vStart) == ' ') vStart++;
            if (vStart < s.length() && s.charAt(vStart) == '"') {
                StringBuilder val = new StringBuilder();
                int j = vStart + 1;
                while (j < s.length()) {
                    char ch = s.charAt(j);
                    if (ch == '\\' && j + 1 < s.length()) {
                        val.append(s.charAt(j + 1));
                        j += 2;
                    } else if (ch == '"') {
                        j++;
                        break;
                    } else {
                        val.append(ch);
                        j++;
                    }
                }
                map.put(key, val.toString());
                i = j;
            } else {
                int comma = s.indexOf(',', vStart);
                String rawVal = (comma < 0 ? s.substring(vStart) : s.substring(vStart, comma)).trim();
                map.put(key, "null".equals(rawVal) ? "" : rawVal);
                i = comma < 0 ? s.length() : comma + 1;
            }
        }
        return map;
    }

    private static BigDecimal num(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "");
    }

    private static void sendJson(HttpExchange ex, int status, String json) throws IOException {
        sendText(ex, status, "application/json; charset=UTF-8", json);
    }

    private static void sendText(HttpExchange ex, int status, String contentType, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.getResponseHeaders().set("Cache-Control", "no-store, no-cache, must-revalidate");
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }
}
