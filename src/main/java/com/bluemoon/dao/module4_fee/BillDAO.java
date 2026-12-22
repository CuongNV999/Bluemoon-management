package com.bluemoon.dao.module4_fee;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module2_household.Apartment;
import com.bluemoon.model.module4_fee.Bill;
import com.bluemoon.model.module4_fee.BillDetail;

import java.math.BigDecimal;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** Truy vấn bills và bill_details. */
public class BillDAO {

    /** Một dòng của bảng kê thu tiền. */
    public record BillRow(int billId, String roomNumber, String ownerName, BigDecimal area,
                          int motorbikes, int cars, BigDecimal managementFee, BigDecimal serviceFee,
                          BigDecimal total, String status) { }

    /** Căn hộ đang ở và chưa có hóa đơn trong kỳ. */
    public List<Apartment> findUnbilledApartments(Connection c, int periodId) throws SQLException {
        String sql = """
                SELECT a.apartment_id, a.room_number, a.floor, a.area_m2,
                       a.motorbike_count, a.car_count, a.status
                FROM apartments a
                WHERE a.status = 'OCCUPIED'
                  AND NOT EXISTS (SELECT 1 FROM bills b
                                  WHERE b.apartment_id = a.apartment_id AND b.fee_period_id = ?)
                ORDER BY a.room_number""";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, periodId);
            try (ResultSet rs = ps.executeQuery()) {
                List<Apartment> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(new Apartment(rs.getInt("apartment_id"), rs.getString("room_number"),
                            rs.getInt("floor"), rs.getBigDecimal("area_m2"),
                            rs.getInt("motorbike_count"), rs.getInt("car_count"),
                            rs.getString("status")));
                }
                return list;
            }
        }
    }

    /** Lưu hóa đơn và các dòng chi tiết trong transaction của người gọi. */
    public void insert(Connection c, Bill bill) throws SQLException {
        String sql = "INSERT INTO bills (apartment_id, fee_period_id, total_amount, paid_amount, "
                + "debt_amount, payment_status) VALUES (?, ?, ?, ?, ?, ?) RETURNING bill_id";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, bill.getApartmentId());
            ps.setInt(2, bill.getFeePeriodId());
            ps.setBigDecimal(3, bill.getTotalAmount());
            ps.setBigDecimal(4, bill.getPaidAmount());
            ps.setBigDecimal(5, bill.getDebtAmount());
            ps.setString(6, bill.getPaymentStatus());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                bill.setId(rs.getInt(1));
            }
        }
        for (BillDetail d : bill.getDetails()) {
            insertDetail(c, bill.getId(), d);
        }
    }

    /** Bổ sung một khoản (điện, nước, tự nguyện) vào hóa đơn đã lập. */
    public void addDetail(int billId, BillDetail detail) throws SQLException {
        String sql = """
                UPDATE bills SET total_amount = total_amount + ?,
                       debt_amount = total_amount + ? - paid_amount,
                       payment_status = CASE WHEN paid_amount = 0 THEN 'Chưa nộp'
                                             WHEN paid_amount < total_amount + ? THEN 'Còn nợ'
                                             ELSE 'Đã nộp' END
                WHERE bill_id = ?
                  AND fee_period_id IN (SELECT fee_period_id FROM fee_periods WHERE status <> 'CLOSED')""";
        Connection c = DatabaseConnection.getInstance().getConnection();
        synchronized (DatabaseConnection.class) {
            boolean autoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                insertDetail(c, billId, detail);
                ps.setBigDecimal(1, detail.getSubtotal());
                ps.setBigDecimal(2, detail.getSubtotal());
                ps.setBigDecimal(3, detail.getSubtotal());
                ps.setInt(4, billId);
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Không tìm thấy hóa đơn hoặc kỳ thu đã đóng.");
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(autoCommit);
            }
        }
    }

    private void insertDetail(Connection c, int billId, BillDetail d) throws SQLException {
        String sql = "INSERT INTO bill_details (bill_id, fee_type_id, quantity, unit_price, subtotal) "
                + "VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, billId);
            ps.setInt(2, d.getFeeTypeId());
            ps.setBigDecimal(3, d.getQuantity());
            ps.setBigDecimal(4, d.getUnitPrice());
            ps.setBigDecimal(5, d.getSubtotal());
            ps.executeUpdate();
        }
    }

    /** Bảng kê của một kỳ. Tiền dịch vụ = tổng tiền - phí quản lý. */
    public List<BillRow> findByPeriod(int periodId) throws SQLException {
        String sql = """
                SELECT b.bill_id, a.room_number,
                       (SELECT r.full_name FROM households h
                          JOIN residents r ON r.resident_id = h.owner_resident_id
                         WHERE h.apartment_id = a.apartment_id AND h.status = 'ACTIVE'
                         LIMIT 1) AS owner_name,
                       a.area_m2, a.motorbike_count, a.car_count,
                       COALESCE((SELECT SUM(d.subtotal) FROM bill_details d
                                   JOIN fee_types f ON f.fee_type_id = d.fee_type_id
                                  WHERE d.bill_id = b.bill_id AND f.fee_code = 'FEE_MGMT'), 0) AS mgmt,
                       COALESCE(b.total_amount, 0) AS total_amount, b.payment_status
                FROM bills b
                JOIN apartments a ON a.apartment_id = b.apartment_id
                WHERE b.fee_period_id = ?
                ORDER BY a.room_number""";
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, periodId);
            try (ResultSet rs = ps.executeQuery()) {
                List<BillRow> rows = new ArrayList<>();
                while (rs.next()) {
                    BigDecimal mgmt = rs.getBigDecimal("mgmt");
                    BigDecimal total = rs.getBigDecimal("total_amount");
                    rows.add(new BillRow(rs.getInt("bill_id"), rs.getString("room_number"),
                            rs.getString("owner_name"), rs.getBigDecimal("area_m2"),
                            rs.getInt("motorbike_count"), rs.getInt("car_count"),
                            mgmt, total.subtract(mgmt), total, rs.getString("payment_status")));
                }
                return rows;
            }
        }
    }
}
