package com.bluemoon.dao.module6_operations;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module6_operations.OperationsModels.*;
import com.bluemoon.service.module6_operations.SchemaMigrationService;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * DAO trung tâm cho Bảng tin Điều hành (Briefing, Mặt bằng tầng, Tuổi nợ)
 * và các phân hệ Vận hành (Phản ánh, Đặt tiện ích, Bảo trì CMMS, Thông báo BQL).
 */
public class OperationsDAO {

    public List<FloorApartmentCard> getFloorMap() throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        return getFloorMap(DatabaseConnection.getInstance().getConnection());
    }

    public List<FloorApartmentCard> getFloorMap(Connection conn) throws SQLException {
        String sql = """
                SELECT a.apartment_id, a.room_number, a.floor, a.area_m2, a.status AS apt_status,
                       a.motorbike_count, a.car_count,
                       (SELECT r.full_name FROM households h
                          JOIN residents r ON r.resident_id = h.owner_resident_id
                         WHERE h.apartment_id = a.apartment_id AND h.status = 'ACTIVE'
                         LIMIT 1) AS owner_name,
                       (SELECT COUNT(*) FROM households h
                          JOIN residents r ON r.household_id = h.household_id
                         WHERE h.apartment_id = a.apartment_id AND h.status = 'ACTIVE'
                           AND r.status NOT IN ('Đã qua đời', 'Đã chuyển đi')) AS resident_count,
                       b.bill_id, fp.period_name, fp.due_date, b.total_amount, b.paid_amount,
                       b.debt_amount, b.payment_status
                  FROM apartments a
                  LEFT JOIN LATERAL (
                      SELECT b1.* FROM bills b1
                        JOIN fee_periods fp1 ON fp1.fee_period_id = b1.fee_period_id
                       WHERE b1.apartment_id = a.apartment_id
                       ORDER BY fp1.year DESC, fp1.month DESC, b1.bill_id DESC
                       LIMIT 1
                  ) b ON TRUE
                  LEFT JOIN fee_periods fp ON fp.fee_period_id = b.fee_period_id
                 ORDER BY a.floor, a.room_number""";
        List<FloorApartmentCard> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Date due = rs.getDate("due_date");
                int rawBillId = rs.getInt("bill_id");
                Integer billId = rs.wasNull() ? null : rawBillId;
                list.add(new FloorApartmentCard(
                        rs.getInt("apartment_id"),
                        rs.getString("room_number"),
                        rs.getInt("floor"),
                        rs.getBigDecimal("area_m2"),
                        rs.getString("apt_status"),
                        rs.getString("owner_name"),
                        rs.getInt("resident_count"),
                        rs.getInt("motorbike_count"),
                        rs.getInt("car_count"),
                        billId,
                        rs.getString("period_name"),
                        due == null ? null : due.toLocalDate(),
                        rs.getBigDecimal("total_amount"),
                        rs.getBigDecimal("paid_amount"),
                        rs.getBigDecimal("debt_amount"),
                        rs.getString("payment_status")
                ));
            }
        }
        return list;
    }

    public List<DebtAgingRow> getDebtAging() throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        return getDebtAging(DatabaseConnection.getInstance().getConnection());
    }

    public List<DebtAgingRow> getDebtAging(Connection conn) throws SQLException {
        String sql = """
                SELECT b.bill_id, a.room_number,
                       COALESCE((SELECT r.full_name FROM households h
                                   JOIN residents r ON r.resident_id = h.owner_resident_id
                                  WHERE h.apartment_id = a.apartment_id AND h.status = 'ACTIVE'
                                  LIMIT 1), 'Chưa có chủ hộ') AS owner_name,
                       fp.period_name, fp.due_date, b.debt_amount
                  FROM bills b
                  JOIN apartments a ON a.apartment_id = b.apartment_id
                  JOIN fee_periods fp ON fp.fee_period_id = b.fee_period_id
                 WHERE b.debt_amount > 0
                 ORDER BY fp.due_date ASC, b.debt_amount DESC, a.room_number""";
        List<DebtAgingRow> rows = new ArrayList<>();
        LocalDate today = LocalDate.now();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                LocalDate due = rs.getDate("due_date").toLocalDate();
                long overdueDays = Math.max(0L, ChronoUnit.DAYS.between(due, today));
                String bucket = classifyDebtBucket(overdueDays);
                rows.add(new DebtAgingRow(
                        rs.getInt("bill_id"),
                        rs.getString("room_number"),
                        rs.getString("owner_name"),
                        rs.getString("period_name"),
                        due,
                        rs.getBigDecimal("debt_amount"),
                        overdueDays,
                        bucket
                ));
            }
        }
        return rows;
    }

    public static String classifyDebtBucket(long daysOverdue) {
        if (daysOverdue <= 0) return "Chưa quá hạn";
        if (daysOverdue <= 15) return "Quá hạn 1–15 ngày";
        if (daysOverdue <= 30) return "Quá hạn 16–30 ngày";
        return "Quá hạn > 30 ngày";
    }

    public List<ExpiringResidenceRow> getExpiringTemporaryResidences(int withinDays) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        return getExpiringTemporaryResidences(DatabaseConnection.getInstance().getConnection(), withinDays);
    }

    public List<ExpiringResidenceRow> getExpiringTemporaryResidences(Connection conn, int withinDays) throws SQLException {
        String sql = """
                SELECT r.resident_id, r.full_name, a.room_number, dc.change_type, dc.end_date, dc.reason
                  FROM demographic_changes dc
                  JOIN residents r ON r.resident_id = dc.resident_id
                  JOIN households h ON h.household_id = dc.household_id
                  JOIN apartments a ON a.apartment_id = h.apartment_id
                 WHERE dc.end_date IS NOT NULL
                   AND dc.change_type IN ('Tạm trú', 'Tạm vắng')
                   AND dc.end_date <= CURRENT_DATE + (? * INTERVAL '1 day')
                 ORDER BY dc.end_date ASC""";
        List<ExpiringResidenceRow> rows = new ArrayList<>();
        LocalDate today = LocalDate.now();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, Math.max(0, withinDays));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    LocalDate endDate = rs.getDate("end_date").toLocalDate();
                    long rem = ChronoUnit.DAYS.between(today, endDate);
                    rows.add(new ExpiringResidenceRow(
                            rs.getInt("resident_id"),
                            rs.getString("full_name"),
                            rs.getString("room_number"),
                            rs.getString("change_type"),
                            endDate,
                            rem,
                            rs.getString("reason")
                    ));
                }
            }
        }
        return rows;
    }

    public BriefingSummary getBriefingSummary() throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        return getBriefingSummary(DatabaseConnection.getInstance().getConnection());
    }

    public BriefingSummary getBriefingSummary(Connection conn) throws SQLException {
        int expiring = getExpiringTemporaryResidences(conn, 15).size();
        List<DebtAgingRow> debts = getDebtAging(conn);
        int b1 = 0, b2 = 0, b3 = 0;
        BigDecimal totalDebt = BigDecimal.ZERO;
        for (DebtAgingRow d : debts) {
            totalDebt = totalDebt.add(d.debtAmount());
            if (d.daysOverdue() >= 1 && d.daysOverdue() <= 15) b1++;
            else if (d.daysOverdue() <= 30 && d.daysOverdue() > 15) b2++;
            else if (d.daysOverdue() > 30) b3++;
        }
        int pendingFb = countQuery(conn, "SELECT COUNT(*) FROM resident_feedbacks WHERE status <> 'Hoàn thành'");
        int pendingBk = countQuery(conn, "SELECT COUNT(*) FROM utility_bookings WHERE status = 'PENDING'");
        int dueMaint = countQuery(conn, "SELECT COUNT(*) FROM maintenance_tasks WHERE status <> 'Hoàn thành' AND next_due_date <= CURRENT_DATE + INTERVAL '7 day'");
        int vacantApts = countQuery(conn, "SELECT COUNT(*) FROM apartments WHERE status = 'VACANT'");
        return new BriefingSummary(expiring, b1, b2, b3, totalDebt, pendingFb, pendingBk, dueMaint, vacantApts);
    }

    private int countQuery(Connection conn, String sql) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    // ==================== PHẢN ÁNH CƯ DÂN ====================

    public List<ResidentFeedback> findFeedbacks(String statusFilter) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        return findFeedbacks(DatabaseConnection.getInstance().getConnection(), statusFilter);
    }

    public List<ResidentFeedback> findFeedbacks(Connection conn, String statusFilter) throws SQLException {
        String st = statusFilter == null ? "" : statusFilter.trim();
        String sql = """
                SELECT rf.feedback_id, rf.ticket_code, rf.apartment_id, a.room_number,
                       rf.resident_name, rf.category, rf.title, rf.description,
                       rf.priority, rf.status, rf.assigned_staff, rf.resolution_note,
                       rf.created_at, rf.updated_at
                  FROM resident_feedbacks rf
                  JOIN apartments a ON a.apartment_id = rf.apartment_id
                 WHERE (? = '' OR ? = 'Tất cả' OR rf.status = ?)
                 ORDER BY CASE rf.status WHEN 'Chờ tiếp nhận' THEN 1 WHEN 'Đang xử lý' THEN 2 ELSE 3 END,
                          rf.created_at DESC""";
        List<ResidentFeedback> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, st);
            ps.setString(2, st);
            ps.setString(3, st);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp c = rs.getTimestamp("created_at");
                    Timestamp u = rs.getTimestamp("updated_at");
                    list.add(new ResidentFeedback(
                            rs.getInt("feedback_id"),
                            rs.getString("ticket_code"),
                            rs.getInt("apartment_id"),
                            rs.getString("room_number"),
                            rs.getString("resident_name"),
                            rs.getString("category"),
                            rs.getString("title"),
                            rs.getString("description"),
                            rs.getString("priority"),
                            rs.getString("status"),
                            rs.getString("assigned_staff"),
                            rs.getString("resolution_note"),
                            c == null ? null : c.toLocalDateTime(),
                            u == null ? null : u.toLocalDateTime()
                    ));
                }
            }
        }
        return list;
    }

    public String createFeedback(Connection conn, int apartmentId, String residentName,
                                 String category, String title, String description, String priority)
            throws SQLException {
        String code = "PA-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String sql = """
                INSERT INTO resident_feedbacks
                    (ticket_code, apartment_id, resident_name, category, title, description, priority, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'Chờ tiếp nhận')""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, code);
            ps.setInt(2, apartmentId);
            ps.setString(3, residentName);
            ps.setString(4, category);
            ps.setString(5, title);
            ps.setString(6, description);
            ps.setString(7, priority == null || priority.isBlank() ? "Trung bình" : priority);
            ps.executeUpdate();
        }
        return code;
    }

    public void updateFeedbackProgress(int feedbackId, String status, String assignedStaff, String note)
            throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        Connection conn = DatabaseConnection.getInstance().getConnection();
        String sql = """
                UPDATE resident_feedbacks
                   SET status = ?, assigned_staff = ?, resolution_note = ?, updated_at = CURRENT_TIMESTAMP
                 WHERE feedback_id = ?""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setString(2, assignedStaff);
            ps.setString(3, note);
            ps.setInt(4, feedbackId);
            ps.executeUpdate();
        }
    }

    // ==================== ĐĂNG KÝ TIỆN ÍCH ====================

    public List<UtilityBooking> findBookings() throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        return findBookings(DatabaseConnection.getInstance().getConnection());
    }

    public List<UtilityBooking> findBookings(Connection conn) throws SQLException {
        String sql = """
                SELECT ub.booking_id, ub.booking_code, ub.apartment_id, a.room_number,
                       ub.resident_name, ub.facility_name, ub.booking_date, ub.time_slot,
                       ub.status, ub.notes, ub.created_at
                  FROM utility_bookings ub
                  JOIN apartments a ON a.apartment_id = ub.apartment_id
                 ORDER BY ub.booking_date DESC, ub.booking_id DESC""";
        List<UtilityBooking> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Date bd = rs.getDate("booking_date");
                Timestamp ct = rs.getTimestamp("created_at");
                list.add(new UtilityBooking(
                        rs.getInt("booking_id"),
                        rs.getString("booking_code"),
                        rs.getInt("apartment_id"),
                        rs.getString("room_number"),
                        rs.getString("resident_name"),
                        rs.getString("facility_name"),
                        bd == null ? null : bd.toLocalDate(),
                        rs.getString("time_slot"),
                        rs.getString("status"),
                        rs.getString("notes"),
                        ct == null ? null : ct.toLocalDateTime()
                ));
            }
        }
        return list;
    }

    public String createBooking(Connection conn, int apartmentId, String residentName,
                                String facilityName, LocalDate bookingDate, String timeSlot, String notes)
            throws SQLException {
        String checkSql = """
                SELECT 1 FROM utility_bookings
                 WHERE facility_name = ? AND booking_date = ? AND time_slot = ? AND status = 'APPROVED'
                 LIMIT 1""";
        try (PreparedStatement chk = conn.prepareStatement(checkSql)) {
            chk.setString(1, facilityName);
            chk.setDate(2, Date.valueOf(bookingDate));
            chk.setString(3, timeSlot);
            try (ResultSet rs = chk.executeQuery()) {
                if (rs.next()) {
                    throw new IllegalStateException("Khung giờ này đã có hộ khác được duyệt.");
                }
            }
        }
        String code = "TI-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String sql = """
                INSERT INTO utility_bookings
                    (booking_code, apartment_id, resident_name, facility_name, booking_date, time_slot, status, notes)
                VALUES (?, ?, ?, ?, ?, ?, 'PENDING', ?)""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, code);
            ps.setInt(2, apartmentId);
            ps.setString(3, residentName);
            ps.setString(4, facilityName);
            ps.setDate(5, Date.valueOf(bookingDate));
            ps.setString(6, timeSlot);
            ps.setString(7, notes);
            ps.executeUpdate();
        }
        return code;
    }

    public void updateBookingStatus(int bookingId, String status) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        Connection conn = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE utility_bookings SET status = ? WHERE booking_id = ?")) {
            ps.setString(1, status);
            ps.setInt(2, bookingId);
            ps.executeUpdate();
        }
    }

    // ==================== BẢO TRÌ KỸ THUẬT (CMMS) ====================

    public List<MaintenanceTask> findMaintenanceTasks() throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        return findMaintenanceTasks(DatabaseConnection.getInstance().getConnection());
    }

    public List<MaintenanceTask> findMaintenanceTasks(Connection conn) throws SQLException {
        String sql = """
                SELECT task_id, equipment_name, system_group, schedule_cycle, next_due_date,
                       estimated_cost, assignee, status, notes
                  FROM maintenance_tasks
                 ORDER BY next_due_date ASC, task_id DESC""";
        List<MaintenanceTask> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Date d = rs.getDate("next_due_date");
                list.add(new MaintenanceTask(
                        rs.getInt("task_id"),
                        rs.getString("equipment_name"),
                        rs.getString("system_group"),
                        rs.getString("schedule_cycle"),
                        d == null ? null : d.toLocalDate(),
                        rs.getBigDecimal("estimated_cost"),
                        rs.getString("assignee"),
                        rs.getString("status"),
                        rs.getString("notes")
                ));
            }
        }
        return list;
    }

    public void addMaintenanceTask(String equipmentName, String systemGroup, String cycle,
                                   LocalDate nextDueDate, BigDecimal cost, String assignee, String notes)
            throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        Connection conn = DatabaseConnection.getInstance().getConnection();
        String sql = """
                INSERT INTO maintenance_tasks
                    (equipment_name, system_group, schedule_cycle, next_due_date, estimated_cost, assignee, status, notes)
                VALUES (?, ?, ?, ?, ?, ?, 'Sắp tới', ?)""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, equipmentName);
            ps.setString(2, systemGroup);
            ps.setString(3, cycle);
            ps.setDate(4, Date.valueOf(nextDueDate));
            ps.setBigDecimal(5, cost == null ? BigDecimal.ZERO : cost);
            ps.setString(6, assignee);
            ps.setString(7, notes);
            ps.executeUpdate();
        }
    }

    public void updateMaintenanceStatus(int taskId, String status) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        Connection conn = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE maintenance_tasks SET status = ? WHERE task_id = ?")) {
            ps.setString(1, status);
            ps.setInt(2, taskId);
            ps.executeUpdate();
        }
    }

    // ==================== THÔNG BÁO BAN QUẢN LÝ ====================

    public List<BuildingAnnouncement> findAnnouncements() throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        return findAnnouncements(DatabaseConnection.getInstance().getConnection());
    }

    public List<BuildingAnnouncement> findAnnouncements(Connection conn) throws SQLException {
        String sql = """
                SELECT announcement_id, title, category, content, is_pinned, published_by, published_at
                  FROM building_announcements
                 ORDER BY is_pinned DESC, published_at DESC, announcement_id DESC""";
        List<BuildingAnnouncement> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Timestamp ts = rs.getTimestamp("published_at");
                list.add(new BuildingAnnouncement(
                        rs.getInt("announcement_id"),
                        rs.getString("title"),
                        rs.getString("category"),
                        rs.getString("content"),
                        rs.getBoolean("is_pinned"),
                        rs.getString("published_by"),
                        ts == null ? null : ts.toLocalDateTime()
                ));
            }
        }
        return list;
    }

    public void publishAnnouncement(String title, String category, String content,
                                    boolean pinned, String publishedBy) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        Connection conn = DatabaseConnection.getInstance().getConnection();
        String sql = """
                INSERT INTO building_announcements (title, category, content, is_pinned, published_by)
                VALUES (?, ?, ?, ?, ?)""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, title);
            ps.setString(2, category);
            ps.setString(3, content);
            ps.setBoolean(4, pinned);
            ps.setString(5, publishedBy == null || publishedBy.isBlank() ? "Ban quản lý" : publishedBy);
            ps.executeUpdate();
        }
    }
}
