package com.bluemoon.portal;

import com.bluemoon.dao.module6_operations.AuditLogDAO;
import com.bluemoon.dao.module6_operations.MeterDAO;
import com.bluemoon.dao.module6_operations.OperationsDAO;
import com.bluemoon.dao.module6_operations.ResidentAccountDAO;
import com.bluemoon.model.module6_operations.OperationsModels.*;
import com.bluemoon.service.module6_operations.SchemaMigrationService;
import com.bluemoon.util.DbConfigHelper;
import com.bluemoon.util.QrCodeGenerator;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Web Server nhúng ({@link HttpServer}) phục vụ Cổng Thông Tin Cư Dân (yêu cầu đăng nhập
 * bằng tài khoản cư dân) và Webhook tiếp nhận dữ liệu công tơ điện/nước tự động.
 */
public final class PortalServer {

    private static final PortalServer INSTANCE = new PortalServer();
    private static final String BANK_BIN = "970436";
    private static final String ACCOUNT_NO = "1026889999";
    private static final String COOKIE_NAME = "BM_PORTAL_TOKEN";
    private static final SecureRandom RANDOM = new SecureRandom();

    private HttpServer server;
    private ExecutorService executor;
    private int boundPort = 8080;

    private final OperationsDAO operationsDAO = new OperationsDAO();
    private final MeterDAO meterDAO = new MeterDAO();
    private final ResidentAccountDAO accountDAO = new ResidentAccountDAO();
    private final Map<String, ResidentAccount> sessions = new ConcurrentHashMap<>();

    private PortalServer() {
    }

    public static PortalServer getInstance() {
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

    /** Trả về danh sách URL (localhost + LAN IPv4 nếu có) để cư dân dùng điện thoại cùng Wi-Fi truy cập. */
    public synchronized List<String> getAccessUrls() {
        List<String> urls = new ArrayList<>();
        urls.add("http://localhost:" + boundPort);
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface nif = ifaces.nextElement();
                if (!nif.isUp() || nif.isLoopback()) continue;
                Enumeration<InetAddress> addrs = nif.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address) {
                        urls.add("http://" + addr.getHostAddress() + ":" + boundPort);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return urls;
    }

    public synchronized void start(int port) throws IOException, SQLException {
        if (server != null) {
            return;
        }
        try (Connection conn = DbConfigHelper.openConnection()) {
            SchemaMigrationService.ensureExtendedSchema(conn);
        }
        server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        boundPort = server.getAddress().getPort();
        executor = Executors.newFixedThreadPool(4);
        server.setExecutor(executor);

        server.createContext("/", this::handleRoot);
        server.createContext("/api/auth/login", this::handleLogin);
        server.createContext("/api/auth/logout", this::handleLogout);
        server.createContext("/api/auth/me", this::handleMe);
        server.createContext("/api/auth/change-password", this::handleChangePassword);
        server.createContext("/api/overview", this::handleOverview);
        server.createContext("/api/resident/bills/detail", this::handleResidentBillDetail);
        server.createContext("/api/resident/bills", this::handleResidentBills);
        server.createContext("/api/resident/maintenance", this::handleResidentMaintenance);
        server.createContext("/api/resident/floor-plan", this::handleResidentFloorPlan);
        server.createContext("/api/resident/parking-map", this::handleResidentParkingMap);
        server.createContext("/api/resident/demographics", this::handleResidentDemographics);
        server.createContext("/api/resident/dashboard", this::handleResidentDashboard);
        server.createContext("/api/feedbacks", this::handleFeedbacks);
        server.createContext("/api/bookings", this::handleBookings);
        server.createContext("/api/smart-meters/ingest", this::handleSmartMeterIngest);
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
    }

    private void handleRoot(HttpExchange ex) throws IOException {
        if (!"/".equals(ex.getRequestURI().getPath())) {
            sendJson(ex, 404, "{\"error\":\"API endpoint không tồn tại\"}");
            return;
        }
        if (!"GET".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        try (InputStream in = PortalServer.class.getResourceAsStream("/portal/index.html")) {
            if (in == null) {
                sendText(ex, 404, "text/plain; charset=UTF-8", "Portal HTML not found");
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
            String username = body.getOrDefault("username", "");
            String password = body.getOrDefault("password", "");
            Optional<ResidentAccount> auth = accountDAO.authenticate(conn, username, password);
            if (auth.isEmpty()) {
                sendJson(ex, 401, "{\"error\":\"Sai tên đăng nhập, mật khẩu hoặc tài khoản đang bị khóa.\"}");
                return;
            }
            ResidentAccount acc = auth.get();
            String token = generateToken();
            sessions.put(token, acc);
            ex.getResponseHeaders().add("Set-Cookie",
                    COOKIE_NAME + "=" + token + "; Path=/; HttpOnly; SameSite=Lax");
            AuditLogDAO.record(conn, acc.username(), "RESIDENT", "PORTAL_LOGIN", "RESIDENT_ACCOUNT",
                    acc.roomNumber(), "Cư dân căn " + acc.roomNumber() + " đăng nhập Cổng Thông Tin");
            sendJson(ex, 200, "{\"token\":\"" + esc(token) + "\",\"account\":" + accountJson(acc) + "}");
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleLogout(HttpExchange ex) throws IOException {
        String token = extractToken(ex);
        if (token != null) {
            sessions.remove(token);
        }
        ex.getResponseHeaders().add("Set-Cookie", COOKIE_NAME + "=; Path=/; Max-Age=0; HttpOnly");
        sendJson(ex, 200, "{\"ok\":true}");
    }

    private void handleMe(HttpExchange ex) throws IOException {
        ResidentAccount acc = requireAuth(ex);
        if (acc == null) return;
        sendJson(ex, 200, accountJson(acc));
    }

    private void handleChangePassword(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        ResidentAccount acc = requireAuth(ex);
        if (acc == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            Map<String, String> body = parseFlatJson(readBody(ex));
            boolean ok = accountDAO.changeOwnPassword(conn, acc.accountId(),
                    body.getOrDefault("oldPassword", ""),
                    body.getOrDefault("newPassword", ""));
            if (!ok) {
                sendJson(ex, 400, "{\"error\":\"Mật khẩu hiện tại không đúng.\"}");
                return;
            }
            AuditLogDAO.record(conn, acc.username(), "RESIDENT", "CHANGE_PASSWORD", "RESIDENT_ACCOUNT",
                    acc.roomNumber(), "Cư dân tự đổi mật khẩu Cổng Thông Tin");
            sendJson(ex, 200, "{\"ok\":true}");
        } catch (IllegalArgumentException e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleOverview(HttpExchange ex) throws IOException {
        try (Connection conn = DbConfigHelper.openConnection()) {
            List<BuildingAnnouncement> anns = operationsDAO.findAnnouncements(conn);
            List<MaintenanceTask> maint = operationsDAO.findMaintenanceTasks(conn);
            long activeMaint = maint.stream()
                    .filter(m -> "Đang bảo trì".equals(m.status()) || "Quá hạn".equals(m.status()) || "Sắp tới".equals(m.status()))
                    .count();
            StringBuilder json = new StringBuilder("{");
            json.append("\"activeMaintenanceCount\":").append(activeMaint)
                    .append(",\"announcements\":[");
            for (int i = 0; i < anns.size(); i++) {
                BuildingAnnouncement a = anns.get(i);
                if (i > 0) json.append(',');
                json.append("{\"id\":").append(a.announcementId())
                        .append(",\"title\":\"").append(esc(a.title())).append('"')
                        .append(",\"category\":\"").append(esc(a.category())).append('"')
                        .append(",\"content\":\"").append(esc(a.content())).append('"')
                        .append(",\"pinned\":").append(a.pinned())
                        .append(",\"publishedBy\":\"").append(esc(a.publishedBy())).append('"')
                        .append(",\"publishedAt\":\"").append(a.publishedAt() == null ? "" : a.publishedAt().toString()).append("\"}");
            }
            json.append("]}");
            sendJson(ex, 200, json.toString());
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleResidentDashboard(HttpExchange ex) throws IOException {
        ResidentAccount acc = requireAuth(ex);
        if (acc == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            FloorApartmentCard card = operationsDAO.getFloorMap(conn).stream()
                    .filter(c -> c.apartmentId() == acc.apartmentId())
                    .findFirst().orElse(null);
            List<ResidentMonthlyBill> bills = accountDAO.findMonthlyBillsByApartment(conn, acc.apartmentId());
            List<BuildingAnnouncement> anns = operationsDAO.findAnnouncements(conn);
            List<MaintenanceTask> maint = operationsDAO.findMaintenanceTasks(conn);

            StringBuilder sb = new StringBuilder("{");
            sb.append("\"account\":").append(accountJson(acc));
            sb.append(",\"apartment\":");
            if (card != null) {
                sb.append("{\"roomNumber\":\"").append(esc(card.roomNumber())).append('"')
                        .append(",\"floor\":").append(card.floor())
                        .append(",\"areaM2\":").append(card.areaM2())
                        .append(",\"residentCount\":").append(card.residentCount())
                        .append(",\"motorbikeCount\":").append(card.motorbikeCount())
                        .append(",\"carCount\":").append(card.carCount()).append('}');
            } else {
                sb.append("null");
            }
            sb.append(",\"bills\":").append(billsJson(bills));
            sb.append(",\"maintenance\":").append(maintenanceJson(maint));
            sb.append(",\"vehicles\":[");
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT vehicle_type, plate_number, card_code, status FROM vehicles WHERE apartment_id = ? ORDER BY vehicle_id")) {
                ps.setInt(1, acc.apartmentId());
                try (ResultSet rs = ps.executeQuery()) {
                    boolean first = true;
                    while (rs.next()) {
                        if (!first) sb.append(',');
                        first = false;
                        sb.append("{\"type\":\"").append(esc(rs.getString("vehicle_type"))).append('"')
                                .append(",\"plate\":\"").append(esc(rs.getString("plate_number"))).append('"')
                                .append(",\"cardCode\":\"").append(esc(rs.getString("card_code"))).append('"')
                                .append(",\"status\":\"").append(esc(rs.getString("status"))).append("\"}");
                    }
                }
            }
            sb.append("],\"announcements\":[");
            for (int i = 0; i < anns.size(); i++) {
                BuildingAnnouncement a = anns.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"id\":").append(a.announcementId())
                        .append(",\"title\":\"").append(esc(a.title())).append('"')
                        .append(",\"category\":\"").append(esc(a.category())).append('"')
                        .append(",\"content\":\"").append(esc(a.content())).append('"')
                        .append(",\"pinned\":").append(a.pinned()).append('}');
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleResidentBills(HttpExchange ex) throws IOException {
        ResidentAccount acc = requireAuth(ex);
        if (acc == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            List<ResidentMonthlyBill> bills = accountDAO.findMonthlyBillsByApartment(conn, acc.apartmentId());
            sendJson(ex, 200, billsJson(bills));
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleResidentBillDetail(HttpExchange ex) throws IOException {
        ResidentAccount acc = requireAuth(ex);
        if (acc == null) return;
        Map<String, String> params = parseQuery(ex.getRequestURI().getRawQuery());
        int billId;
        try {
            billId = Integer.parseInt(params.getOrDefault("billId", "0"));
        } catch (NumberFormatException e) {
            sendJson(ex, 400, "{\"error\":\"Mã hóa đơn không hợp lệ\"}");
            return;
        }
        try (Connection conn = DbConfigHelper.openConnection()) {
            String headerSql = """
                    SELECT b.bill_id, fp.period_name, fp.month, fp.year, fp.due_date,
                           b.total_amount, b.paid_amount, b.debt_amount, b.payment_status
                      FROM bills b
                      JOIN fee_periods fp ON fp.fee_period_id = b.fee_period_id
                     WHERE b.bill_id = ? AND b.apartment_id = ?
                     LIMIT 1""";
            String periodName;
            BigDecimal total, paid, debt;
            String status, dueText;
            int month, year;
            try (PreparedStatement ps = conn.prepareStatement(headerSql)) {
                ps.setInt(1, billId);
                ps.setInt(2, acc.apartmentId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        sendJson(ex, 404, "{\"error\":\"Không tìm thấy hóa đơn của căn hộ này.\"}");
                        return;
                    }
                    periodName = rs.getString("period_name");
                    month = rs.getInt("month");
                    year = rs.getInt("year");
                    dueText = rs.getDate("due_date") == null ? "" : rs.getDate("due_date").toString();
                    total = rs.getBigDecimal("total_amount");
                    paid = rs.getBigDecimal("paid_amount");
                    debt = rs.getBigDecimal("debt_amount");
                    status = rs.getString("payment_status");
                }
            }

            String purpose = "BM " + acc.roomNumber() + " T" + String.format("%02d%d", month, year);
            String qrPayload = QrCodeGenerator.buildVietQrPayload(BANK_BIN, ACCOUNT_NO, debt, purpose);
            String qrSvg = QrCodeGenerator.toSvg(qrPayload, 190);

            StringBuilder sb = new StringBuilder("{");
            sb.append("\"billId\":").append(billId)
                    .append(",\"roomNumber\":\"").append(esc(acc.roomNumber())).append('"')
                    .append(",\"periodName\":\"").append(esc(periodName)).append('"')
                    .append(",\"dueDate\":\"").append(esc(dueText)).append('"')
                    .append(",\"totalAmount\":").append(total)
                    .append(",\"paidAmount\":").append(paid)
                    .append(",\"debtAmount\":").append(debt)
                    .append(",\"paymentStatus\":\"").append(esc(status)).append('"')
                    .append(",\"qrPayload\":\"").append(esc(qrPayload)).append('"')
                    .append(",\"qrSvg\":\"").append(esc(qrSvg)).append('"')
                    .append(",\"details\":[");

            String detSql = """
                    SELECT ft.fee_name, ft.fee_category, ft.calculation_unit, bd.quantity, bd.unit_price, bd.subtotal
                      FROM bill_details bd
                      JOIN fee_types ft ON ft.fee_type_id = bd.fee_type_id
                     WHERE bd.bill_id = ?
                     ORDER BY ft.fee_type_id""";
            try (PreparedStatement ps = conn.prepareStatement(detSql)) {
                ps.setInt(1, billId);
                try (ResultSet rs = ps.executeQuery()) {
                    boolean first = true;
                    while (rs.next()) {
                        if (!first) sb.append(',');
                        first = false;
                        sb.append("{\"feeName\":\"").append(esc(rs.getString("fee_name"))).append('"')
                                .append(",\"category\":\"").append(esc(rs.getString("fee_category"))).append('"')
                                .append(",\"unit\":\"").append(esc(rs.getString("calculation_unit"))).append('"')
                                .append(",\"quantity\":").append(rs.getBigDecimal("quantity"))
                                .append(",\"unitPrice\":").append(rs.getBigDecimal("unit_price"))
                                .append(",\"subtotal\":").append(rs.getBigDecimal("subtotal")).append('}');
                    }
                }
            }
            sb.append("],\"receipts\":[");
            String recSql = """
                    SELECT pr.receipt_code, pr.amount_paid, pr.payment_method, pr.payment_date, pr.notes
                      FROM payment_receipts pr
                     WHERE pr.bill_id = ?
                     ORDER BY pr.payment_date DESC, pr.receipt_id DESC""";
            try (PreparedStatement ps = conn.prepareStatement(recSql)) {
                ps.setInt(1, billId);
                try (ResultSet rs = ps.executeQuery()) {
                    boolean first = true;
                    while (rs.next()) {
                        if (!first) sb.append(',');
                        first = false;
                        sb.append("{\"receiptCode\":\"").append(esc(rs.getString("receipt_code"))).append('"')
                                .append(",\"amountPaid\":").append(rs.getBigDecimal("amount_paid"))
                                .append(",\"method\":\"").append(esc(rs.getString("payment_method"))).append('"')
                                .append(",\"paymentDate\":\"").append(rs.getDate("payment_date").toString()).append('"')
                                .append(",\"notes\":\"").append(esc(rs.getString("notes"))).append("\"}");
                    }
                }
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    /** Trả sơ đồ bãi đỗ xe hầm BlueMoon (Khu B xe máy 4 chữ U lồng nhau + Khu A ô tô). */
    private void handleResidentParkingMap(HttpExchange ex) throws IOException {
        ResidentAccount acc = requireAuth(ex);
        if (acc == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            List<FloorApartmentCard> apts = operationsDAO.getFloorMap(conn);
            List<String> bikeSlots = new ArrayList<>();
            List<String> carSlots = new ArrayList<>();
            for (FloorApartmentCard a : apts) {
                String room = a.roomNumber() != null ? a.roomNumber() : "N/A";
                for (int i = 0; i < a.motorbikeCount(); i++) bikeSlots.add(room);
                for (int i = 0; i < a.carCount(); i++) carSlots.add(room);
            }
            int totalBikeSlots = 76;
            int totalCarSlots = Math.max(18, ((carSlots.size() + 5) / 6) * 6);

            StringBuilder sb = new StringBuilder("{");
            sb.append("\"myRoom\":\"").append(esc(acc.roomNumber())).append('"')
                    .append(",\"totalBikeSlots\":").append(totalBikeSlots)
                    .append(",\"totalCarSlots\":").append(totalCarSlots)
                    .append(",\"bikeSlots\":[");
            for (int i = 0; i < bikeSlots.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append('"').append(esc(bikeSlots.get(i))).append('"');
            }
            sb.append("],\"carSlots\":[");
            for (int i = 0; i < carSlots.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append('"').append(esc(carSlots.get(i))).append('"');
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleResidentMaintenance(HttpExchange ex) throws IOException {
        ResidentAccount acc = requireAuth(ex);
        if (acc == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            List<MaintenanceTask> list = operationsDAO.findMaintenanceTasks(conn);
            sendJson(ex, 200, maintenanceJson(list));
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    /** Trả sơ đồ kiến trúc các tầng cho cư dân; chỉ kèm tên chủ hộ & công nợ cho căn hộ của chính người đăng nhập. */
    private void handleResidentFloorPlan(HttpExchange ex) throws IOException {
        ResidentAccount acc = requireAuth(ex);
        if (acc == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            List<FloorApartmentCard> apts = operationsDAO.getFloorMap(conn);
            List<MaintenanceTask> maint = operationsDAO.findMaintenanceTasks(conn);

            StringBuilder sb = new StringBuilder("{");
            sb.append("\"myRoom\":\"").append(esc(acc.roomNumber())).append('"')
                    .append(",\"apartments\":[");
            for (int i = 0; i < apts.size(); i++) {
                FloorApartmentCard a = apts.get(i);
                boolean mine = a.apartmentId() == acc.apartmentId();
                if (i > 0) sb.append(',');
                sb.append("{\"roomNumber\":\"").append(esc(a.roomNumber())).append('"')
                        .append(",\"floor\":").append(a.floor())
                        .append(",\"areaM2\":").append(a.areaM2())
                        .append(",\"status\":\"").append(esc(a.apartmentStatus())).append('"')
                        .append(",\"isMine\":").append(mine);
                if (mine) {
                    sb.append(",\"ownerName\":\"").append(esc(acc.fullName())).append('"')
                            .append(",\"debtAmount\":").append(a.latestDebt() == null ? 0 : a.latestDebt())
                            .append(",\"paymentStatus\":\"").append(esc(a.paymentStatus() == null ? "Chưa lập HĐ" : a.paymentStatus())).append('"');
                }
                sb.append('}');
            }
            sb.append("],\"maintenance\":").append(maintenanceJson(maint)).append('}');
            sendJson(ex, 200, sb.toString());
        } catch (SQLException e) {
            sendJson(ex, 500, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    /** Cổng cư dân: xem và gửi khai báo Tạm trú / Tạm vắng / Khai tử thuộc hộ gia đình mình. */
    private void handleResidentDemographics(HttpExchange ex) throws IOException {
        ResidentAccount acc = requireAuth(ex);
        if (acc == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            Integer householdId = null;
            String householdCode = "";
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT household_id, household_code FROM households WHERE apartment_id = ? AND status = 'ACTIVE' ORDER BY household_id DESC LIMIT 1")) {
                ps.setInt(1, acc.apartmentId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        householdId = rs.getInt("household_id");
                        householdCode = rs.getString("household_code");
                    }
                }
            }

            if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                if (householdId == null) {
                    sendJson(ex, 400, "{\"error\":\"Căn hộ chưa có sổ hộ khẩu đang hoạt động để khai báo.\"}");
                    return;
                }
                Map<String, String> body = parseFlatJson(readBody(ex));
                String changeType = body.getOrDefault("changeType", "").trim();
                if (!"Tạm trú".equals(changeType) && !"Tạm vắng".equals(changeType) && !"Khai tử".equals(changeType)) {
                    sendJson(ex, 400, "{\"error\":\"Loại khai báo phải là Tạm trú, Tạm vắng hoặc Khai tử.\"}");
                    return;
                }
                String startRaw = body.getOrDefault("startDate", "").trim();
                if (startRaw.isEmpty()) {
                    sendJson(ex, 400, "{\"error\":\"Vui lòng chọn ngày bắt đầu.\"}");
                    return;
                }
                LocalDate startDate = LocalDate.parse(startRaw);
                LocalDate endDate = null;
                if (!"Khai tử".equals(changeType)) {
                    String endRaw = body.getOrDefault("endDate", "").trim();
                    if (endRaw.isEmpty()) {
                        sendJson(ex, 400, "{\"error\":\"Vui lòng chọn ngày kết thúc.\"}");
                        return;
                    }
                    endDate = LocalDate.parse(endRaw);
                    if (endDate.isBefore(startDate)) {
                        sendJson(ex, 400, "{\"error\":\"Ngày kết thúc không được trước ngày bắt đầu.\"}");
                        return;
                    }
                }

                String reason = body.getOrDefault("reason", "").trim();
                String dest = body.getOrDefault("destinationAddress", "").trim();
                String resSel = body.getOrDefault("residentId", "").trim();
                String targetStatus = switch (changeType) {
                    case "Tạm trú" -> "Tạm trú";
                    case "Tạm vắng" -> "Tạm vắng";
                    case "Khai tử" -> "Đã qua đời";
                    default -> "Thường trú";
                };

                boolean prevAuto = conn.getAutoCommit();
                conn.setAutoCommit(false);
                int residentId;
                String residentName;
                int changeId;
                try {
                    if ("NEW".equalsIgnoreCase(resSel)) {
                        if (!"Tạm trú".equals(changeType)) {
                            throw new IllegalArgumentException("Chỉ có thể thêm người mới khi khai báo Tạm trú.");
                        }
                        residentName = body.getOrDefault("guestName", "").trim();
                        String guestDobRaw = body.getOrDefault("guestDob", "").trim();
                        String guestGender = body.getOrDefault("guestGender", "Nam").trim();
                        String guestIdCard = body.getOrDefault("guestIdCard", "").trim();
                        String guestPhone = body.getOrDefault("guestPhone", "").trim();
                        String guestRel = body.getOrDefault("guestRelation", "Khách tạm trú").trim();
                        if (residentName.isEmpty() || guestDobRaw.isEmpty()) {
                            throw new IllegalArgumentException("Vui lòng nhập Họ tên và Ngày sinh người tạm trú mới.");
                        }
                        try (PreparedStatement ps = conn.prepareStatement("""
                                INSERT INTO residents (household_id, full_name, dob, gender, id_card, relation_with_owner, phone, status)
                                VALUES (?, ?, ?, ?, ?, ?, ?, 'Tạm trú') RETURNING resident_id""")) {
                            ps.setInt(1, householdId);
                            ps.setString(2, residentName);
                            ps.setDate(3, java.sql.Date.valueOf(LocalDate.parse(guestDobRaw)));
                            ps.setString(4, guestGender.isEmpty() ? "Nam" : guestGender);
                            if (guestIdCard.isEmpty()) ps.setNull(5, java.sql.Types.VARCHAR);
                            else ps.setString(5, guestIdCard);
                            ps.setString(6, guestRel.isEmpty() ? "Khách tạm trú" : guestRel);
                            ps.setString(7, guestPhone);
                            try (ResultSet rs = ps.executeQuery()) {
                                rs.next();
                                residentId = rs.getInt(1);
                            }
                        }
                    } else {
                        residentId = Integer.parseInt(resSel.isEmpty() ? "0" : resSel);
                        try (PreparedStatement chk = conn.prepareStatement(
                                "SELECT full_name FROM residents WHERE resident_id = ? AND household_id = ?")) {
                            chk.setInt(1, residentId);
                            chk.setInt(2, householdId);
                            try (ResultSet rs = chk.executeQuery()) {
                                if (!rs.next()) {
                                    throw new IllegalArgumentException("Nhân khẩu không thuộc hộ gia đình của bạn.");
                                }
                                residentName = rs.getString("full_name");
                            }
                        }
                        try (PreparedStatement upd = conn.prepareStatement(
                                "UPDATE residents SET status = ? WHERE resident_id = ?")) {
                            upd.setString(1, targetStatus);
                            upd.setInt(2, residentId);
                            upd.executeUpdate();
                        }
                    }

                    try (PreparedStatement ins = conn.prepareStatement("""
                            INSERT INTO demographic_changes
                                (resident_id, household_id, change_type, start_date, end_date, reason, destination_address, is_cancelled)
                            VALUES (?, ?, ?, ?, ?, ?, ?, FALSE) RETURNING change_id""")) {
                        ins.setInt(1, residentId);
                        ins.setInt(2, householdId);
                        ins.setString(3, changeType);
                        ins.setDate(4, java.sql.Date.valueOf(startDate));
                        if (endDate != null) ins.setDate(5, java.sql.Date.valueOf(endDate));
                        else ins.setNull(5, java.sql.Types.DATE);
                        ins.setString(6, reason);
                        ins.setString(7, dest);
                        try (ResultSet rs = ins.executeQuery()) {
                            rs.next();
                            changeId = rs.getInt(1);
                        }
                    }

                    AuditLogDAO.record(conn, acc.username(), "RESIDENT", "RESIDENT_DEMOGRAPHIC",
                            "DEMOGRAPHIC_CHANGE", String.valueOf(changeId),
                            "Căn " + acc.roomNumber() + " khai báo " + changeType + ": " + residentName);
                    conn.commit();
                } catch (Exception txEx) {
                    conn.rollback();
                    throw txEx;
                } finally {
                    conn.setAutoCommit(prevAuto);
                }
                sendJson(ex, 201, "{\"ok\":true,\"changeId\":" + changeId + "}");
                return;
            }

            StringBuilder sb = new StringBuilder("{");
            sb.append("\"householdCode\":\"").append(esc(householdCode)).append('"')
                    .append(",\"members\":[");
            if (householdId != null) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT resident_id, full_name, dob, gender, relation_with_owner, status FROM residents WHERE household_id = ? ORDER BY resident_id")) {
                    ps.setInt(1, householdId);
                    try (ResultSet rs = ps.executeQuery()) {
                        boolean first = true;
                        while (rs.next()) {
                            if (!first) sb.append(',');
                            first = false;
                            java.sql.Date dob = rs.getDate("dob");
                            sb.append("{\"residentId\":").append(rs.getInt("resident_id"))
                                    .append(",\"fullName\":\"").append(esc(rs.getString("full_name"))).append('"')
                                    .append(",\"dob\":\"").append(dob == null ? "" : dob.toString()).append('"')
                                    .append(",\"gender\":\"").append(esc(rs.getString("gender"))).append('"')
                                    .append(",\"relation\":\"").append(esc(rs.getString("relation_with_owner"))).append('"')
                                    .append(",\"status\":\"").append(esc(rs.getString("status"))).append("\"}");
                        }
                    }
                }
            }
            sb.append("],\"changes\":[");
            if (householdId != null) {
                try (PreparedStatement ps = conn.prepareStatement("""
                        SELECT dc.change_id, dc.resident_id, r.full_name, dc.change_type,
                               dc.start_date, dc.end_date, dc.reason, dc.destination_address, dc.is_cancelled
                          FROM demographic_changes dc
                          JOIN residents r ON r.resident_id = dc.resident_id
                         WHERE dc.household_id = ?
                         ORDER BY dc.change_id DESC""")) {
                    ps.setInt(1, householdId);
                    try (ResultSet rs = ps.executeQuery()) {
                        boolean first = true;
                        while (rs.next()) {
                            if (!first) sb.append(',');
                            first = false;
                            java.sql.Date sd = rs.getDate("start_date");
                            java.sql.Date ed = rs.getDate("end_date");
                            sb.append("{\"changeId\":").append(rs.getInt("change_id"))
                                    .append(",\"residentName\":\"").append(esc(rs.getString("full_name"))).append('"')
                                    .append(",\"changeType\":\"").append(esc(rs.getString("change_type"))).append('"')
                                    .append(",\"startDate\":\"").append(sd == null ? "" : sd.toString()).append('"')
                                    .append(",\"endDate\":\"").append(ed == null ? "" : ed.toString()).append('"')
                                    .append(",\"reason\":\"").append(esc(rs.getString("reason"))).append('"')
                                    .append(",\"destinationAddress\":\"").append(esc(rs.getString("destination_address"))).append('"')
                                    .append(",\"cancelled\":").append(rs.getBoolean("is_cancelled")).append('}');
                        }
                    }
                }
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        } catch (SQLException sqlEx) {
            String msg = "23505".equals(sqlEx.getSQLState()) ? "Số CCCD/CMND này đã tồn tại trong hệ thống." : sqlEx.getMessage();
            sendJson(ex, 400, "{\"error\":\"" + esc(msg) + "\"}");
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleFeedbacks(HttpExchange ex) throws IOException {
        ResidentAccount acc = requireAuth(ex);
        if (acc == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            if ("GET".equalsIgnoreCase(ex.getRequestMethod())) {
                List<ResidentFeedback> list = operationsDAO.findFeedbacks(conn, "Tất cả").stream()
                        .filter(f -> f.apartmentId() == acc.apartmentId())
                        .toList();
                StringBuilder sb = new StringBuilder("[");
                for (int i = 0; i < list.size(); i++) {
                    ResidentFeedback f = list.get(i);
                    if (i > 0) sb.append(',');
                    sb.append("{\"ticketCode\":\"").append(esc(f.ticketCode())).append('"')
                            .append(",\"roomNumber\":\"").append(esc(f.roomNumber())).append('"')
                            .append(",\"residentName\":\"").append(esc(f.residentName())).append('"')
                            .append(",\"category\":\"").append(esc(f.category())).append('"')
                            .append(",\"title\":\"").append(esc(f.title())).append('"')
                            .append(",\"priority\":\"").append(esc(f.priority())).append('"')
                            .append(",\"status\":\"").append(esc(f.status())).append('"')
                            .append(",\"assignedStaff\":\"").append(esc(f.assignedStaff() == null ? "—" : f.assignedStaff())).append("\"}");
                }
                sb.append(']');
                sendJson(ex, 200, sb.toString());
                return;
            }
            if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                Map<String, String> body = parseFlatJson(readBody(ex));
                String code = operationsDAO.createFeedback(
                        conn,
                        acc.apartmentId(),
                        acc.fullName(),
                        body.getOrDefault("category", "Khác"),
                        body.getOrDefault("title", ""),
                        body.getOrDefault("description", ""),
                        body.getOrDefault("priority", "Trung bình")
                );
                AuditLogDAO.record(conn, acc.username(), "RESIDENT", "CREATE_FEEDBACK", "FEEDBACK", code,
                        "Căn " + acc.roomNumber() + " gửi phản ánh: " + body.getOrDefault("title", ""));
                sendJson(ex, 201, "{\"ticketCode\":\"" + esc(code) + "\"}");
                return;
            }
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private void handleBookings(HttpExchange ex) throws IOException {
        ResidentAccount acc = requireAuth(ex);
        if (acc == null) return;
        try (Connection conn = DbConfigHelper.openConnection()) {
            if ("GET".equalsIgnoreCase(ex.getRequestMethod())) {
                List<UtilityBooking> list = operationsDAO.findBookings(conn).stream()
                        .filter(b -> b.apartmentId() == acc.apartmentId())
                        .toList();
                StringBuilder sb = new StringBuilder("[");
                for (int i = 0; i < list.size(); i++) {
                    UtilityBooking b = list.get(i);
                    if (i > 0) sb.append(',');
                    sb.append("{\"bookingCode\":\"").append(esc(b.bookingCode())).append('"')
                            .append(",\"roomNumber\":\"").append(esc(b.roomNumber())).append('"')
                            .append(",\"residentName\":\"").append(esc(b.residentName())).append('"')
                            .append(",\"facilityName\":\"").append(esc(b.facilityName())).append('"')
                            .append(",\"bookingDate\":\"").append(b.bookingDate() == null ? "" : b.bookingDate().toString()).append('"')
                            .append(",\"timeSlot\":\"").append(esc(b.timeSlot())).append('"')
                            .append(",\"status\":\"").append(esc(b.status())).append("\"}");
                }
                sb.append(']');
                sendJson(ex, 200, sb.toString());
                return;
            }
            if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                Map<String, String> body = parseFlatJson(readBody(ex));
                LocalDate date = LocalDate.parse(body.getOrDefault("bookingDate", LocalDate.now().plusDays(1).toString()));
                String code = operationsDAO.createBooking(
                        conn,
                        acc.apartmentId(),
                        acc.fullName(),
                        body.getOrDefault("facilityName", "Khu BBQ sân vườn"),
                        date,
                        body.getOrDefault("timeSlot", "17:30 - 21:00"),
                        body.getOrDefault("notes", "")
                );
                AuditLogDAO.record(conn, acc.username(), "RESIDENT", "CREATE_BOOKING", "UTILITY_BOOKING", code,
                        "Căn " + acc.roomNumber() + " đặt tiện ích " + body.getOrDefault("facilityName", "") + " ngày " + date);
                sendJson(ex, 201, "{\"bookingCode\":\"" + esc(code) + "\"}");
                return;
            }
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    /** Endpoint tiếp nhận dữ liệu tự động gửi về từ công tơ điện/nước hàng tháng. */
    private void handleSmartMeterIngest(HttpExchange ex) throws IOException {
        try (Connection conn = DbConfigHelper.openConnection()) {
            if ("GET".equalsIgnoreCase(ex.getRequestMethod())) {
                Map<String, String> params = parseQuery(ex.getRequestURI().getRawQuery());
                int periodId = Integer.parseInt(params.getOrDefault("periodId", "2"));
                String type = params.getOrDefault("type", MeterDAO.TYPE_WATER);
                List<UtilityMeter> list = meterDAO.findByPeriodAndType(conn, periodId, type);
                StringBuilder sb = new StringBuilder("[");
                for (int i = 0; i < list.size(); i++) {
                    UtilityMeter m = list.get(i);
                    if (i > 0) sb.append(',');
                    sb.append("{\"roomNumber\":\"").append(esc(m.roomNumber())).append('"')
                            .append(",\"prevReading\":").append(m.prevReading())
                            .append(",\"currReading\":").append(m.currReading())
                            .append(",\"usageAmount\":").append(m.usageAmount())
                            .append(",\"source\":\"").append(esc(m.recordedBy())).append('"')
                            .append(",\"anomaly\":").append(m.anomaly())
                            .append(",\"anomalyNote\":\"").append(esc(m.anomalyNote() == null ? "" : m.anomalyNote())).append("\"}");
                }
                sb.append(']');
                sendJson(ex, 200, sb.toString());
                return;
            }
            if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                Map<String, String> body = parseFlatJson(readBody(ex));
                int aptId = Integer.parseInt(body.getOrDefault("apartmentId", "0"));
                int periodId = Integer.parseInt(body.getOrDefault("feePeriodId", "2"));
                String type = body.getOrDefault("meterType", MeterDAO.TYPE_WATER);
                BigDecimal prev = new BigDecimal(body.get("prevReading"));
                BigDecimal curr = new BigDecimal(body.get("currReading"));
                UtilityMeter saved = meterDAO.upsertReading(conn, aptId, periodId, type, prev, curr, "smart_meter_auto");
                AuditLogDAO.record(conn, "smart_meter_auto", "IOT_GATEWAY", "SMART_METER_INGEST", "UTILITY_METER",
                        saved.roomNumber(), "Nhận dữ liệu công tơ tự động " + type + ": " + prev + " -> " + curr);
                sendJson(ex, 201, "{\"roomNumber\":\"" + esc(saved.roomNumber()) + "\",\"usage\":" + saved.usageAmount()
                        + ",\"source\":\"smart_meter_auto\",\"anomaly\":" + saved.anomaly()
                        + ",\"anomalyNote\":\"" + esc(saved.anomalyNote() == null ? "" : saved.anomalyNote()) + "\"}");
                return;
            }
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
        }
    }

    private ResidentAccount requireAuth(HttpExchange ex) throws IOException {
        String token = extractToken(ex);
        ResidentAccount acc = token == null ? null : sessions.get(token);
        if (acc == null) {
            sendJson(ex, 401, "{\"error\":\"Vui lòng đăng nhập bằng tài khoản cư dân.\"}");
            return null;
        }
        return acc;
    }

    private static String extractToken(HttpExchange ex) {
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7).trim();
        }
        String cookieHeader = ex.getRequestHeaders().getFirst("Cookie");
        if (cookieHeader != null) {
            for (String part : cookieHeader.split(";")) {
                String[] kv = part.trim().split("=", 2);
                if (kv.length == 2 && COOKIE_NAME.equals(kv[0].trim())) {
                    return kv[1].trim();
                }
            }
        }
        return null;
    }

    private static String generateToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String accountJson(ResidentAccount a) {
        return "{\"accountId\":" + a.accountId()
                + ",\"apartmentId\":" + a.apartmentId()
                + ",\"roomNumber\":\"" + esc(a.roomNumber()) + '"'
                + ",\"username\":\"" + esc(a.username()) + '"'
                + ",\"fullName\":\"" + esc(a.fullName()) + '"'
                + ",\"phone\":\"" + esc(a.phone() == null ? "" : a.phone()) + '"'
                + ",\"status\":\"" + esc(a.status()) + "\"}";
    }

    private static String billsJson(List<ResidentMonthlyBill> bills) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < bills.size(); i++) {
            ResidentMonthlyBill b = bills.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"billId\":").append(b.billId())
                    .append(",\"feePeriodId\":").append(b.feePeriodId())
                    .append(",\"periodName\":\"").append(esc(b.periodName())).append('"')
                    .append(",\"month\":").append(b.month())
                    .append(",\"year\":").append(b.year())
                    .append(",\"dueDate\":\"").append(b.dueDate() == null ? "" : b.dueDate().toString()).append('"')
                    .append(",\"totalAmount\":").append(b.totalAmount())
                    .append(",\"paidAmount\":").append(b.paidAmount())
                    .append(",\"debtAmount\":").append(b.debtAmount())
                    .append(",\"paymentStatus\":\"").append(esc(b.paymentStatus())).append("\"}");
        }
        sb.append(']');
        return sb.toString();
    }

    private static String maintenanceJson(List<MaintenanceTask> list) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            MaintenanceTask m = list.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"taskId\":").append(m.taskId())
                    .append(",\"equipmentName\":\"").append(esc(m.equipmentName())).append('"')
                    .append(",\"systemGroup\":\"").append(esc(m.systemGroup())).append('"')
                    .append(",\"scheduleCycle\":\"").append(esc(m.scheduleCycle())).append('"')
                    .append(",\"nextDueDate\":\"").append(m.nextDueDate() == null ? "" : m.nextDueDate().toString()).append('"')
                    .append(",\"assignee\":\"").append(esc(m.assignee())).append('"')
                    .append(",\"status\":\"").append(esc(m.status())).append('"')
                    .append(",\"notes\":\"").append(esc(m.notes() == null ? "" : m.notes())).append("\"}");
        }
        sb.append(']');
        return sb.toString();
    }

    private static String readBody(HttpExchange ex) throws IOException {
        try (InputStream in = ex.getRequestBody()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void sendJson(HttpExchange ex, int status, String json) throws IOException {
        sendText(ex, status, "application/json; charset=UTF-8", json);
    }

    private static void sendText(HttpExchange ex, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }

    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> map = new HashMap<>();
        if (raw == null || raw.isBlank()) return map;
        for (String pair : raw.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                map.put(k, v);
            }
        }
        return map;
    }

    static Map<String, String> parseFlatJson(String raw) {
        Map<String, String> map = new HashMap<>();
        if (raw == null) return map;
        String s = raw.trim();
        if (s.startsWith("{")) s = s.substring(1);
        if (s.endsWith("}")) s = s.substring(0, s.length() - 1);
        boolean inQuote = false;
        StringBuilder tok = new StringBuilder();
        List<String> pairs = new ArrayList<>();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '"' && (i == 0 || s.charAt(i - 1) != '\\')) {
                inQuote = !inQuote;
            }
            if (ch == ',' && !inQuote) {
                pairs.add(tok.toString());
                tok.setLength(0);
            } else {
                tok.append(ch);
            }
        }
        if (!tok.isEmpty()) pairs.add(tok.toString());
        for (String p : pairs) {
            int colon = p.indexOf(':');
            if (colon > 0) {
                String k = unquote(p.substring(0, colon));
                String v = unquote(p.substring(colon + 1));
                map.put(k, v);
            }
        }
        return map;
    }

    private static String unquote(String v) {
        String t = v.trim();
        if (t.startsWith("\"") && t.endsWith("\"") && t.length() >= 2) {
            t = t.substring(1, t.length() - 1);
        }
        return t.replace("\\\"", "\"").replace("\\n", "\n");
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "")
                .replace("\n", "\\n");
    }
}
