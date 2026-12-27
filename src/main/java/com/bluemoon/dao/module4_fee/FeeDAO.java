package com.bluemoon.dao.module4_fee;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module4_fee.FeePeriod;
import com.bluemoon.model.module4_fee.FeeType;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** Truy vấn fee_types và fee_periods. */
public class FeeDAO {

    public List<FeeType> findAllFeeTypes() throws SQLException {
        String sql = "SELECT fee_type_id, fee_code, fee_name, fee_category, calculation_unit, "
                + "default_unit_price, is_mandatory, COALESCE(is_active, TRUE) AS is_active "
                + "FROM fee_types ORDER BY fee_type_id";
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<FeeType> list = new ArrayList<>();
            while (rs.next()) {
                list.add(mapFeeType(rs));
            }
            return list;
        }
    }

    /** Chỉ lấy các loại phí đang hoạt động (is_active = TRUE) để tính vào bảng kê/hóa đơn mới. */
    public List<FeeType> findActiveFeeTypes() throws SQLException {
        String sql = "SELECT fee_type_id, fee_code, fee_name, fee_category, calculation_unit, "
                + "default_unit_price, is_mandatory, COALESCE(is_active, TRUE) AS is_active "
                + "FROM fee_types WHERE COALESCE(is_active, TRUE) = TRUE ORDER BY fee_type_id";
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<FeeType> list = new ArrayList<>();
            while (rs.next()) {
                list.add(mapFeeType(rs));
            }
            return list;
        }
    }

    private FeeType mapFeeType(ResultSet rs) throws SQLException {
        FeeType f = new FeeType();
        f.setId(rs.getInt("fee_type_id"));
        f.setCode(rs.getString("fee_code"));
        f.setName(rs.getString("fee_name"));
        f.setCategory(rs.getString("fee_category"));
        f.setCalculationUnit(rs.getString("calculation_unit"));
        f.setUnitPrice(rs.getBigDecimal("default_unit_price"));
        f.setMandatory(rs.getBoolean("is_mandatory"));
        f.setActive(rs.getBoolean("is_active"));
        return f;
    }

    public void insertFeeType(FeeType f) throws SQLException {
        String sql = "INSERT INTO fee_types (fee_code, fee_name, fee_category, calculation_unit, "
                + "default_unit_price, is_mandatory, is_active) VALUES (?, ?, ?, ?, ?, ?, TRUE)";
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, f);
            ps.executeUpdate();
        }
    }

    public void updateFeeType(FeeType f) throws SQLException {
        String sql = "UPDATE fee_types SET fee_code = ?, fee_name = ?, fee_category = ?, "
                + "calculation_unit = ?, default_unit_price = ?, is_mandatory = ? WHERE fee_type_id = ?";
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, f);
            ps.setInt(7, f.getId());
            ps.executeUpdate();
        }
    }

    public boolean existsFeeCode(String code, Integer excludeFeeTypeId) throws SQLException {
        String sql = excludeFeeTypeId == null
                ? "SELECT 1 FROM fee_types WHERE LOWER(fee_code) = LOWER(?) LIMIT 1"
                : "SELECT 1 FROM fee_types WHERE LOWER(fee_code) = LOWER(?) AND fee_type_id <> ? LIMIT 1";
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, code == null ? "" : code.trim());
            if (excludeFeeTypeId != null) {
                ps.setInt(2, excludeFeeTypeId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public boolean isFeeTypeInUse(int feeTypeId) throws SQLException {
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT 1 FROM bill_details WHERE fee_type_id = ? LIMIT 1")) {
            ps.setInt(1, feeTypeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Xóa mềm: tạm ngưng áp dụng loại phí (không mất lịch sử hóa đơn cũ). */
    public void deleteFeeType(int id) throws SQLException {
        updateFeeTypeActive(id, false);
    }

    /** Xóa cứng khỏi DB (chỉ gọi khi isFeeTypeInUse == false). */
    public void hardDeleteFeeType(int id) throws SQLException {
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(
                "DELETE FROM fee_types WHERE fee_type_id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    /** Khôi phục lại loại phí đã tạm ngưng. */
    public void restoreFeeType(int id) throws SQLException {
        updateFeeTypeActive(id, true);
    }

    public void updateFeeTypeActive(int id, boolean active) throws SQLException {
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE fee_types SET is_active = ? WHERE fee_type_id = ?")) {
            ps.setBoolean(1, active);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    private void bind(PreparedStatement ps, FeeType f) throws SQLException {
        ps.setString(1, f.getCode() == null ? "" : f.getCode().trim());
        ps.setString(2, f.getName() == null ? "" : f.getName().trim());
        ps.setString(3, f.getCategory());
        ps.setString(4, f.getCalculationUnit() == null ? "" : f.getCalculationUnit().trim());
        ps.setBigDecimal(5, f.getUnitPrice());
        ps.setBoolean(6, f.isMandatory());
    }

    /** Tự động đóng (CLOSED) các đợt thu PROCESSING/OPEN đã quá hạn nộp. */
    public int autoCloseExpiredPeriods() throws SQLException {
        String sql = "UPDATE fee_periods SET status = 'CLOSED' "
                + "WHERE status IN ('PROCESSING', 'OPEN') "
                + "AND due_date IS NOT NULL AND due_date < CURRENT_DATE";
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            return ps.executeUpdate();
        }
    }

    public List<FeePeriod> findAllPeriods() throws SQLException {
        String sql = "SELECT fee_period_id, month, year, period_name, due_date, status "
                + "FROM fee_periods ORDER BY year DESC, month DESC";
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<FeePeriod> list = new ArrayList<>();
            while (rs.next()) {
                FeePeriod p = new FeePeriod();
                p.setId(rs.getInt("fee_period_id"));
                p.setMonth(rs.getInt("month"));
                p.setYear(rs.getInt("year"));
                p.setName(rs.getString("period_name"));
                Date due = rs.getDate("due_date");
                p.setDueDate(due == null ? null : due.toLocalDate());
                p.setStatus(rs.getString("status"));
                list.add(p);
            }
            return list;
        }
    }

    public void insertPeriod(FeePeriod p) throws SQLException {
        String sql = "INSERT INTO fee_periods (month, year, period_name, due_date, status) "
                + "VALUES (?, ?, ?, ?, ?)";
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, p.getMonth());
            ps.setInt(2, p.getYear());
            ps.setString(3, p.getName());
            ps.setDate(4, p.getDueDate() == null ? null : Date.valueOf(p.getDueDate()));
            ps.setString(5, p.getStatus());
            ps.executeUpdate();
        }
    }

    public boolean existsPeriodMonthYear(int month, int year, Integer excludePeriodId) throws SQLException {
        String sql = excludePeriodId == null
                ? "SELECT 1 FROM fee_periods WHERE month = ? AND year = ? LIMIT 1"
                : "SELECT 1 FROM fee_periods WHERE month = ? AND year = ? AND fee_period_id <> ? LIMIT 1";
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, month);
            ps.setInt(2, year);
            if (excludePeriodId != null) {
                ps.setInt(3, excludePeriodId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public void updatePeriod(FeePeriod p) throws SQLException {
        String sql = "UPDATE fee_periods SET month = ?, year = ?, period_name = ?, due_date = ?, status = ? "
                + "WHERE fee_period_id = ?";
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, p.getMonth());
            ps.setInt(2, p.getYear());
            ps.setString(3, p.getName());
            ps.setDate(4, p.getDueDate() == null ? null : Date.valueOf(p.getDueDate()));
            ps.setString(5, p.getStatus());
            ps.setInt(6, p.getId());
            ps.executeUpdate();
        }
    }

    public void updatePeriodStatus(int periodId, String status) throws SQLException {
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE fee_periods SET status = ? WHERE fee_period_id = ?")) {
            ps.setString(1, status);
            ps.setInt(2, periodId);
            ps.executeUpdate();
        }
    }
}
