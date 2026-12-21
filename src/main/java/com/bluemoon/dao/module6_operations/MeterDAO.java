package com.bluemoon.dao.module6_operations;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module6_operations.OperationsModels.UtilityMeter;
import com.bluemoon.service.module6_operations.SchemaMigrationService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * DAO quản lý chỉ số Điện/Nước ({@code utility_meters}), phát hiện bất thường tiêu thụ
 * và đồng bộ chi tiết phí vào bảng {@code bills} & {@code bill_details}.
 */
public class MeterDAO {

    public static final String TYPE_WATER = "WATER";
    public static final String TYPE_ELECTRIC = "ELECTRIC";
    private static final BigDecimal ANOMALY_MULTIPLIER = new BigDecimal("2.00");
    private static final BigDecimal MIN_SIGNIFICANT_WATER = new BigDecimal("25.00");
    private static final BigDecimal MIN_SIGNIFICANT_ELECTRIC = new BigDecimal("450.00");

    public record AnomalyCheck(boolean anomaly, String note, BigDecimal rollingAvg) {
    }

    public List<UtilityMeter> findByPeriodAndType(int periodId, String meterType) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        return findByPeriodAndType(DatabaseConnection.getInstance().getConnection(), periodId, meterType);
    }

    public List<UtilityMeter> findByPeriodAndType(Connection conn, int periodId, String meterType) throws SQLException {
        String sql = """
                SELECT um.meter_id, um.apartment_id, a.room_number, um.fee_period_id, fp.period_name,
                       um.meter_type, um.prev_reading, um.curr_reading, um.usage_amount,
                       um.is_anomaly, um.anomaly_note, um.synced_to_bill, um.recorded_by, um.recorded_at,
                       COALESCE((SELECT AVG(h.usage_amount)
                                   FROM (SELECT m2.usage_amount
                                           FROM utility_meters m2
                                          WHERE m2.apartment_id = um.apartment_id
                                            AND m2.meter_type = um.meter_type
                                            AND m2.fee_period_id <> um.fee_period_id
                                          ORDER BY m2.fee_period_id DESC
                                          LIMIT 3) h), 0) AS avg_prev3
                  FROM utility_meters um
                  JOIN apartments a ON a.apartment_id = um.apartment_id
                  JOIN fee_periods fp ON fp.fee_period_id = um.fee_period_id
                 WHERE um.fee_period_id = ? AND um.meter_type = ?
                 ORDER BY a.room_number""";
        List<UtilityMeter> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, periodId);
            ps.setString(2, meterType);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp ts = rs.getTimestamp("recorded_at");
                    list.add(new UtilityMeter(
                            rs.getInt("meter_id"),
                            rs.getInt("apartment_id"),
                            rs.getString("room_number"),
                            rs.getInt("fee_period_id"),
                            rs.getString("period_name"),
                            rs.getString("meter_type"),
                            rs.getBigDecimal("prev_reading"),
                            rs.getBigDecimal("curr_reading"),
                            rs.getBigDecimal("usage_amount"),
                            rs.getBigDecimal("avg_prev3").setScale(2, RoundingMode.HALF_UP),
                            rs.getBoolean("is_anomaly"),
                            rs.getString("anomaly_note"),
                            rs.getBoolean("synced_to_bill"),
                            rs.getString("recorded_by"),
                            ts == null ? null : ts.toLocalDateTime()
                    ));
                }
            }
        }
        return list;
    }

    /** Lưu / cập nhật chỉ số kèm tự động đánh giá bất thường so với trung bình 3 kỳ trước. */
    public UtilityMeter upsertReading(int apartmentId, int periodId, String meterType,
                                      BigDecimal prevReading, BigDecimal currReading, String recordedBy)
            throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        return upsertReading(DatabaseConnection.getInstance().getConnection(),
                apartmentId, periodId, meterType, prevReading, currReading, recordedBy);
    }

    public UtilityMeter upsertReading(Connection conn, int apartmentId, int periodId, String meterType,
                                      BigDecimal prevReading, BigDecimal currReading, String recordedBy)
            throws SQLException {
        if (prevReading == null || currReading == null || prevReading.signum() < 0 || currReading.signum() < 0) {
            throw new IllegalArgumentException("Chỉ số công tơ không được âm.");
        }
        BigDecimal usage = currReading.subtract(prevReading).setScale(2, RoundingMode.HALF_UP);
        BigDecimal avg3 = averageLast3Periods(conn, apartmentId, periodId, meterType);
        AnomalyCheck check = evaluateAnomaly(meterType, prevReading, currReading, avg3);
        BigDecimal safeUsage = usage.signum() < 0 ? BigDecimal.ZERO : usage;

        String sql = """
                INSERT INTO utility_meters
                    (apartment_id, fee_period_id, meter_type, prev_reading, curr_reading, usage_amount,
                     is_anomaly, anomaly_note, synced_to_bill, recorded_by, recorded_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, FALSE, ?, CURRENT_TIMESTAMP)
                ON CONFLICT (apartment_id, fee_period_id, meter_type)
                DO UPDATE SET prev_reading = EXCLUDED.prev_reading,
                              curr_reading = EXCLUDED.curr_reading,
                              usage_amount = EXCLUDED.usage_amount,
                              is_anomaly = EXCLUDED.is_anomaly,
                              anomaly_note = EXCLUDED.anomaly_note,
                              synced_to_bill = FALSE,
                              recorded_by = EXCLUDED.recorded_by,
                              recorded_at = CURRENT_TIMESTAMP
                RETURNING meter_id""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, apartmentId);
            ps.setInt(2, periodId);
            ps.setString(3, meterType);
            ps.setBigDecimal(4, prevReading.setScale(2, RoundingMode.HALF_UP));
            ps.setBigDecimal(5, currReading.setScale(2, RoundingMode.HALF_UP));
            ps.setBigDecimal(6, safeUsage);
            ps.setBoolean(7, check.anomaly());
            ps.setString(8, check.note());
            ps.setString(9, recordedBy == null || recordedBy.isBlank() ? "system" : recordedBy.trim());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
            }
        }
        return findByPeriodAndType(conn, periodId, meterType).stream()
                .filter(m -> m.apartmentId() == apartmentId)
                .findFirst()
                .orElseThrow();
    }

    /** Đánh giá bất thường thuần túy (dùng được trong unit test không cần DB). */
    public static AnomalyCheck evaluateAnomaly(String meterType, BigDecimal prevReading,
                                               BigDecimal currReading, BigDecimal avgPrev3) {
        if (currReading.compareTo(prevReading) < 0) {
            return new AnomalyCheck(true, "Chỉ số mới nhỏ hơn chỉ số cũ!", avgPrev3);
        }
        BigDecimal usage = currReading.subtract(prevReading);
        if (avgPrev3 != null && avgPrev3.signum() > 0) {
            BigDecimal threshold = avgPrev3.multiply(ANOMALY_MULTIPLIER);
            if (usage.compareTo(threshold) > 0) {
                return new AnomalyCheck(true,
                        "Tăng đột biến (>200% TB 3 kỳ: " + avgPrev3.setScale(1, RoundingMode.HALF_UP) + ")",
                        avgPrev3);
            }
        } else {
            BigDecimal spikeFloor = TYPE_WATER.equals(meterType) ? MIN_SIGNIFICANT_WATER : MIN_SIGNIFICANT_ELECTRIC;
            if (usage.compareTo(spikeFloor) > 0) {
                return new AnomalyCheck(true, "Sản lượng cao bất thường (> " + spikeFloor + ")", BigDecimal.ZERO);
            }
        }
        return new AnomalyCheck(false, null, avgPrev3 == null ? BigDecimal.ZERO : avgPrev3);
    }

    private BigDecimal averageLast3Periods(Connection conn, int apartmentId, int excludePeriodId, String meterType)
            throws SQLException {
        String sql = """
                SELECT COALESCE(AVG(sub.usage_amount), 0) AS avg_u
                  FROM (SELECT usage_amount FROM utility_meters
                         WHERE apartment_id = ? AND meter_type = ? AND fee_period_id <> ?
                         ORDER BY fee_period_id DESC
                         LIMIT 3) sub""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, apartmentId);
            ps.setString(2, meterType);
            ps.setInt(3, excludePeriodId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getBigDecimal("avg_u").setScale(2, RoundingMode.HALF_UP);
                }
            }
        }
        return BigDecimal.ZERO;
    }

    /**
     * Áp các chỉ số chưa đồng bộ của kỳ (WATER -> FEE_WATER, ELECTRIC -> FEE_ELECTRIC)
     * vào bảng {@code bill_details} và cập nhật lại công nợ hóa đơn trong một Transaction.
     */
    public int syncMetersToBills(int periodId, String meterType) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        Connection conn = DatabaseConnection.getInstance().getConnection();
        String feeCode = TYPE_WATER.equals(meterType) ? "FEE_WATER" : "FEE_ELECTRIC";

        synchronized (DatabaseConnection.class) {
            boolean prevAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                String statusSql = "SELECT status FROM fee_periods WHERE fee_period_id = ?";
                try (PreparedStatement ps = conn.prepareStatement(statusSql)) {
                    ps.setInt(1, periodId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next() || "CLOSED".equals(rs.getString("status"))) {
                            throw new IllegalStateException("Kỳ thu không tồn tại hoặc đã đóng (CLOSED).");
                        }
                    }
                }

                int feeTypeId;
                BigDecimal unitPrice;
                String feeSql = "SELECT fee_type_id, default_unit_price FROM fee_types WHERE fee_code = ? LIMIT 1";
                try (PreparedStatement ps = conn.prepareStatement(feeSql)) {
                    ps.setString(1, feeCode);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalStateException("Chưa có loại phí " + feeCode + " trong danh mục.");
                        }
                        feeTypeId = rs.getInt("fee_type_id");
                        unitPrice = rs.getBigDecimal("default_unit_price");
                    }
                }

                List<UtilityMeter> pending = new ArrayList<>();
                for (UtilityMeter m : findByPeriodAndType(conn, periodId, meterType)) {
                    if (!m.syncedToBill() && m.usageAmount().signum() > 0) {
                        pending.add(m);
                    }
                }

                int syncedCount = 0;
                for (UtilityMeter m : pending) {
                    Integer billId = findBillId(conn, m.apartmentId(), periodId);
                    if (billId == null) {
                        continue;
                    }
                    BigDecimal subtotal = m.usageAmount().multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
                    upsertBillDetailAndRecalcBill(conn, billId, feeTypeId, m.usageAmount(), unitPrice, subtotal);
                    markMeterSynced(conn, m.meterId());
                    syncedCount++;
                }

                conn.commit();
                return syncedCount;
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(prevAuto);
            }
        }
    }

    /** Thêm hoặc cập nhật 1 khoản thu ngoài / quỹ tự nguyện vào hóa đơn của căn hộ trong kỳ. */
    public void addExtraFeeToBill(int apartmentId, int periodId, int feeTypeId,
                                  BigDecimal quantity, BigDecimal unitPrice) throws SQLException {
        if (quantity == null || quantity.signum() <= 0 || unitPrice == null || unitPrice.signum() < 0) {
            throw new IllegalArgumentException("Số lượng phải lớn hơn 0 và đơn giá không âm.");
        }
        Connection conn = DatabaseConnection.getInstance().getConnection();
        synchronized (DatabaseConnection.class) {
            boolean prevAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                Integer billId = findBillId(conn, apartmentId, periodId);
                if (billId == null) {
                    throw new IllegalStateException("Căn hộ chưa được lập hóa đơn trong kỳ này. Hãy lập bảng kê trước.");
                }
                BigDecimal subtotal = quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
                upsertBillDetailAndRecalcBill(conn, billId, feeTypeId, quantity, unitPrice, subtotal);
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(prevAuto);
            }
        }
    }

    public Map<String, Integer> roomNumberToApartmentIdMap() throws SQLException {
        Connection conn = DatabaseConnection.getInstance().getConnection();
        Map<String, Integer> map = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT apartment_id, room_number FROM apartments");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                map.put(rs.getString("room_number").trim().toUpperCase(), rs.getInt("apartment_id"));
            }
        }
        return map;
    }

    private Integer findBillId(Connection conn, int apartmentId, int periodId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT bill_id FROM bills WHERE apartment_id = ? AND fee_period_id = ? LIMIT 1")) {
            ps.setInt(1, apartmentId);
            ps.setInt(2, periodId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt("bill_id") : null;
            }
        }
    }

    private void upsertBillDetailAndRecalcBill(Connection conn, int billId, int feeTypeId,
                                               BigDecimal quantity, BigDecimal unitPrice, BigDecimal subtotal)
            throws SQLException {
        try (PreparedStatement del = conn.prepareStatement(
                "DELETE FROM bill_details WHERE bill_id = ? AND fee_type_id = ?")) {
            del.setInt(1, billId);
            del.setInt(2, feeTypeId);
            del.executeUpdate();
        }
        try (PreparedStatement ins = conn.prepareStatement(
                "INSERT INTO bill_details (bill_id, fee_type_id, quantity, unit_price, subtotal) VALUES (?, ?, ?, ?, ?)")) {
            ins.setInt(1, billId);
            ins.setInt(2, feeTypeId);
            ins.setBigDecimal(3, quantity.setScale(2, RoundingMode.HALF_UP));
            ins.setBigDecimal(4, unitPrice.setScale(2, RoundingMode.HALF_UP));
            ins.setBigDecimal(5, subtotal);
            ins.executeUpdate();
        }
        String recalcSql = """
                UPDATE bills
                   SET total_amount = COALESCE((SELECT SUM(subtotal) FROM bill_details WHERE bill_id = ?), 0),
                       debt_amount  = GREATEST(0, COALESCE((SELECT SUM(subtotal) FROM bill_details WHERE bill_id = ?), 0) - paid_amount),
                       payment_status = CASE
                           WHEN paid_amount = 0 THEN 'Chưa nộp'
                           WHEN paid_amount < COALESCE((SELECT SUM(subtotal) FROM bill_details WHERE bill_id = ?), 0) THEN 'Còn nợ'
                           ELSE 'Đã nộp'
                       END
                 WHERE bill_id = ?""";
        try (PreparedStatement upd = conn.prepareStatement(recalcSql)) {
            upd.setInt(1, billId);
            upd.setInt(2, billId);
            upd.setInt(3, billId);
            upd.setInt(4, billId);
            upd.executeUpdate();
        }
    }

    private void markMeterSynced(Connection conn, int meterId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE utility_meters SET synced_to_bill = TRUE WHERE meter_id = ?")) {
            ps.setInt(1, meterId);
            ps.executeUpdate();
        }
    }
}
