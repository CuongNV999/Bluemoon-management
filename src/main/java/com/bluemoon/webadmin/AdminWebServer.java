package com.bluemoon.webadmin;

import com.bluemoon.dao.module5_payment.PaymentDAO;
import com.bluemoon.dao.module6_operations.AuditLogDAO;
import com.bluemoon.dao.module6_operations.OperationsDAO;
import com.bluemoon.model.module1_auth.User;
import com.bluemoon.model.module5_payment.PaymentReceipt;
import com.bluemoon.model.module6_operations.OperationsModels.*;
import com.bluemoon.portal.PortalServer;
import com.bluemoon.service.module5_payment.PaymentService;
import com.bluemoon.service.module5_payment.StatisticService;
import com.bluemoon.service.module5_payment.StatisticService.Granularity;
import com.bluemoon.service.module6_operations.SchemaMigrationService;
import com.bluemoon.util.DbConfigHelper;
import com.bluemoon.util.PasswordUtils;
import com.bluemoon.util.PermissionUtils;
import com.bluemoon.util.PermissionUtils.Feature;
import com.bluemoon.util.QrCodeGenerator;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
    private static final String ACCOUNT_NO = "1026889999";
    private static final SecureRandom RANDOM = new SecureRandom();

    private HttpServer server;
    private ExecutorService executor;
    private int boundPort = 8082;

    private final Map<String, User> sessions = new ConcurrentHashMap<>();
    private final Map<String, User> ssoTokens = new ConcurrentHashMap<>();

    private final OperationsDAO operationsDAO = new OperationsDAO();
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
        server.createContext("/api/admin/bills", this::handleBills);
        server.createContext("/api/admin/receipts", this::handleReceipts);
        server.createContext("/api/admin/payments", this::handleRecordPayment);
        server.createContext("/api/admin/statistics", this::handleStatistics);
        server.createContext("/api/admin/apartments", this::handleApartments);
        server.createContext("/api/admin/households/members", this::handleHouseholdMembers);
        server.createContext("/api/admin/households", this::handleHouseholds);
        server.createContext("/api/admin/residents", this::handleResidents);
        server.createContext("/api/admin/fee-types", this::handleFeeTypes);
        server.createContext("/api/admin/fee-periods/status", this::handleFeePeriodStatus);
        server.createContext("/api/admin/fee-periods", this::handleFeePeriods);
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
        if (token != null) sessions.remove(token);
        ex.getResponseHeaders().add("Set-Cookie", COOKIE_NAME + "=; Path=/; Max-Age=0; HttpOnly");
        sendJson(ex, 200, "{\"ok\":true}");
    }

    private void handleMe(HttpExchange ex) throws IOException {
        User u = requireAuth(ex);
        if (u == null) return;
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
        int billId = Integer.parseInt(q.getOrDefault("billId", "0"));
        if (billId <= 0) {
            sendJson(ex, 200, "{\"receipts\":[]}");
            return;
        }
        try {
            List<PaymentReceipt> list = paymentService.listReceipts(billId);
            StringBuilder sb = new StringBuilder("{\"receipts\":[");
            for (int i = 0; i < list.size(); i++) {
                PaymentReceipt r = list.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"receiptId\":").append(r.receiptId())
                        .append(",\"receiptCode\":\"").append(esc(r.receiptCode())).append('"')
                        .append(",\"paymentDate\":\"").append(r.paymentDate() == null ? "" : r.paymentDate()).append('"')
                        .append(",\"amountPaid\":").append(num(r.amountPaid()))
                        .append(",\"paymentMethod\":\"").append(esc(r.paymentMethod())).append('"')
                        .append(",\"notes\":\"").append(esc(r.notes())).append("\"}");
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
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
        LocalDate from = LocalDate.parse(q.getOrDefault("from", LocalDate.now().minusMonths(5).withDayOfMonth(1).toString()));
        LocalDate to = LocalDate.parse(q.getOrDefault("to", LocalDate.now().toString()));
        Granularity gran = Granularity.valueOf(q.getOrDefault("granularity", "MONTH"));
        try {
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
        String sql = """
                SELECT h.household_id, h.household_code, a.room_number, r.full_name AS owner_name,
                       r.id_card AS owner_cccd, h.date_issued, h.status,
                       (SELECT COUNT(*) FROM residents res WHERE res.household_id = h.household_id) AS member_count
                  FROM households h
                  JOIN apartments a ON a.apartment_id = h.apartment_id
                  LEFT JOIN residents r ON r.resident_id = h.owner_resident_id
                 ORDER BY h.household_id ASC""";
        try (Connection conn = DbConfigHelper.openConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            StringBuilder sb = new StringBuilder("{\"households\":[");
            boolean first = true;
            while (rs.next()) {
                if (!first) sb.append(',');
                first = false;
                Date d = rs.getDate("date_issued");
                sb.append("{\"householdId\":").append(rs.getInt("household_id"))
                        .append(",\"householdCode\":\"").append(esc(rs.getString("household_code"))).append('"')
                        .append(",\"roomNumber\":\"").append(esc(rs.getString("room_number"))).append('"')
                        .append(",\"ownerName\":\"").append(esc(rs.getString("owner_name"))).append('"')
                        .append(",\"ownerCccd\":\"").append(esc(rs.getString("owner_cccd"))).append('"')
                        .append(",\"dateIssued\":\"").append(d == null ? "" : d.toString()).append('"')
                        .append(",\"status\":\"").append(esc(rs.getString("status"))).append('"')
                        .append(",\"memberCount\":").append(rs.getInt("member_count")).append('}');
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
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
                StringBuilder sb = new StringBuilder("{\"members\":[");
                boolean first = true;
                while (rs.next()) {
                    if (!first) sb.append(',');
                    first = false;
                    Date dob = rs.getDate("dob");
                    sb.append("{\"residentId\":").append(rs.getInt("resident_id"))
                            .append(",\"fullName\":\"").append(esc(rs.getString("full_name"))).append('"')
                            .append(",\"dob\":\"").append(dob == null ? "" : dob.toString()).append('"')
                            .append(",\"gender\":\"").append(esc(rs.getString("gender"))).append('"')
                            .append(",\"idCard\":\"").append(esc(rs.getString("id_card"))).append('"')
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
        String sql = """
                SELECT r.resident_id, r.full_name, r.dob, r.gender, r.id_card, r.phone, r.status,
                       r.relation_with_owner, a.room_number, h.household_code
                  FROM residents r
                  LEFT JOIN households h ON h.household_id = r.household_id
                  LEFT JOIN apartments a ON a.apartment_id = h.apartment_id
                 ORDER BY r.resident_id ASC""";
        try (Connection conn = DbConfigHelper.openConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            StringBuilder sb = new StringBuilder("{\"residents\":[");
            boolean first = true;
            while (rs.next()) {
                if (!first) sb.append(',');
                first = false;
                Date dob = rs.getDate("dob");
                sb.append("{\"residentId\":").append(rs.getInt("resident_id"))
                        .append(",\"fullName\":\"").append(esc(rs.getString("full_name"))).append('"')
                        .append(",\"dob\":\"").append(dob == null ? "" : dob.toString()).append('"')
                        .append(",\"gender\":\"").append(esc(rs.getString("gender"))).append('"')
                        .append(",\"idCard\":\"").append(esc(rs.getString("id_card"))).append('"')
                        .append(",\"phone\":\"").append(esc(rs.getString("phone"))).append('"')
                        .append(",\"relation\":\"").append(esc(rs.getString("relation_with_owner"))).append('"')
                        .append(",\"roomNumber\":\"").append(esc(rs.getString("room_number"))).append('"')
                        .append(",\"householdCode\":\"").append(esc(rs.getString("household_code"))).append('"')
                        .append(",\"status\":\"").append(esc(rs.getString("status"))).append("\"}");
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleFeeTypes(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.FEE_MANAGEMENT);
        if (u == null) return;
        String sql = "SELECT fee_type_id, fee_code, fee_name, fee_category, calculation_unit, default_unit_price, is_mandatory, COALESCE(is_active, TRUE) AS is_active FROM fee_types ORDER BY fee_type_id";
        try (Connection conn = DbConfigHelper.openConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            StringBuilder sb = new StringBuilder("{\"feeTypes\":[");
            boolean first = true;
            while (rs.next()) {
                if (!first) sb.append(',');
                first = false;
                sb.append("{\"id\":").append(rs.getInt("fee_type_id"))
                        .append(",\"code\":\"").append(esc(rs.getString("fee_code"))).append('"')
                        .append(",\"name\":\"").append(esc(rs.getString("fee_name"))).append('"')
                        .append(",\"category\":\"").append(esc(rs.getString("fee_category"))).append('"')
                        .append(",\"unit\":\"").append(esc(rs.getString("calculation_unit"))).append('"')
                        .append(",\"unitPrice\":").append(num(rs.getBigDecimal("default_unit_price")))
                        .append(",\"mandatory\":").append(rs.getBoolean("is_mandatory"))
                        .append(",\"active\":").append(rs.getBoolean("is_active")).append('}');
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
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
                int month = Integer.parseInt(body.getOrDefault("month", "1"));
                int year = Integer.parseInt(body.getOrDefault("year", "2026"));
                LocalDate due = LocalDate.parse(body.getOrDefault("dueDate", LocalDate.now().plusDays(15).toString()));
                String status = body.getOrDefault("status", "PROCESSING");
                String idStr = body.getOrDefault("id", "");
                if (idStr.isEmpty()) {
                    String sql = "INSERT INTO fee_periods (month, year, period_name, due_date, status) VALUES (?, ?, ?, ?, ?)";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setInt(1, month);
                        ps.setInt(2, year);
                        ps.setString(3, name);
                        ps.setDate(4, Date.valueOf(due));
                        ps.setString(5, status);
                        ps.executeUpdate();
                    }
                } else {
                    String sql = "UPDATE fee_periods SET month=?, year=?, period_name=?, due_date=?, status=? WHERE fee_period_id=?";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setInt(1, month);
                        ps.setInt(2, year);
                        ps.setString(3, name);
                        ps.setDate(4, Date.valueOf(due));
                        ps.setString(5, status);
                        ps.setInt(6, Integer.parseInt(idStr));
                        ps.executeUpdate();
                    }
                }
                sendJson(ex, 200, "{\"ok\":true}");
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

    private void handleOperations(HttpExchange ex) throws IOException {
        User u = requireAuth(ex);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            List<ResidentFeedback> fbs = operationsDAO.findFeedbacks(conn, "Tất cả");
            List<UtilityBooking> bks = operationsDAO.findBookings(conn);
            List<MaintenanceTask> mts = operationsDAO.findMaintenanceTasks(conn);
            StringBuilder sb = new StringBuilder("{\"feedbacks\":[");
            for (int i = 0; i < fbs.size(); i++) {
                ResidentFeedback f = fbs.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"code\":\"").append(esc(f.ticketCode())).append('"')
                        .append(",\"room\":\"").append(esc(f.roomNumber())).append('"')
                        .append(",\"title\":\"").append(esc(f.title())).append('"')
                        .append(",\"priority\":\"").append(esc(f.priority())).append('"')
                        .append(",\"status\":\"").append(esc(f.status())).append('"')
                        .append(",\"staff\":\"").append(esc(f.assignedStaff())).append("\"}");
            }
            sb.append("],\"bookings\":[");
            for (int i = 0; i < bks.size(); i++) {
                UtilityBooking b = bks.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"code\":\"").append(esc(b.bookingCode())).append('"')
                        .append(",\"room\":\"").append(esc(b.roomNumber())).append('"')
                        .append(",\"facility\":\"").append(esc(b.facilityName())).append('"')
                        .append(",\"date\":\"").append(b.bookingDate() == null ? "" : b.bookingDate()).append('"')
                        .append(",\"slot\":\"").append(esc(b.timeSlot())).append('"')
                        .append(",\"status\":\"").append(esc(b.status())).append("\"}");
            }
            sb.append("],\"maintenance\":[");
            for (int i = 0; i < mts.size(); i++) {
                MaintenanceTask m = mts.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"name\":\"").append(esc(m.equipmentName())).append('"')
                        .append(",\"group\":\"").append(esc(m.systemGroup())).append('"')
                        .append(",\"dueDate\":\"").append(m.nextDueDate() == null ? "" : m.nextDueDate()).append('"')
                        .append(",\"status\":\"").append(esc(m.status())).append("\"}");
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleUsers(HttpExchange ex) throws IOException {
        User u = requireFeature(ex, Feature.USER_MANAGEMENT);
        if (u == null) return;
        try (Connection conn = DbConfigHelper.openConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT user_id, username, full_name, role, status, created_at FROM users ORDER BY user_id");
             ResultSet rs = ps.executeQuery()) {
            StringBuilder sb = new StringBuilder("{\"users\":[");
            boolean first = true;
            while (rs.next()) {
                if (!first) sb.append(',');
                first = false;
                sb.append("{\"userId\":").append(rs.getInt("user_id"))
                        .append(",\"username\":\"").append(esc(rs.getString("username"))).append('"')
                        .append(",\"fullName\":\"").append(esc(rs.getString("full_name"))).append('"')
                        .append(",\"role\":\"").append(esc(rs.getString("role"))).append('"')
                        .append(",\"status\":\"").append(esc(rs.getString("status"))).append("\"}");
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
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
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }
}
