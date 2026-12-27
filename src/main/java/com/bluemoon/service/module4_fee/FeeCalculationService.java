package com.bluemoon.service.module4_fee;

import com.bluemoon.dao.module4_fee.BillDAO;
import com.bluemoon.dao.module4_fee.FeeDAO;
import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module2_household.Apartment;
import com.bluemoon.model.module4_fee.Bill;
import com.bluemoon.model.module4_fee.BillDetail;
import com.bluemoon.model.module4_fee.FeePeriod;
import com.bluemoon.model.module4_fee.FeeType;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tổng tiền = diện tích * đơn giá (các phí theo m2) + số xe máy * đơn giá + số ô tô * đơn giá
 *           + các phí cố định theo hộ + tiền điện/nước (từ utility_meters) + khoản tự nguyện.
 */
public class FeeCalculationService {

    private final FeeDAO feeDAO = new FeeDAO();
    private final BillDAO billDAO = new BillDAO();

    /**
     * Tự động đóng (CLOSED) tất cả các đợt thu đang PROCESSING hoặc OPEN
     * nhưng đã quá hạn nộp (due_date < ngày hiện tại).
     *
     * @return số đợt thu vừa được tự động đóng
     */
    public int autoCloseExpiredPeriods() throws SQLException {
        String sql = "UPDATE fee_periods "
                + "SET status = 'CLOSED' "
                + "WHERE status IN ('PROCESSING', 'OPEN') "
                + "AND due_date IS NOT NULL "
                + "AND due_date < CURRENT_DATE";
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            return ps.executeUpdate();
        }
    }

    /**
     * Tính hóa đơn cho một căn hộ (không ghi vào database).
     *
     * @param extras fee_type_id -> số lượng, dùng cho điện/nước (số tiêu thụ) và khoản tự nguyện.
     */
    public Bill calculate(Apartment apartment, int periodId, List<FeeType> feeTypes,
                          Map<Integer, BigDecimal> extras) {
        Bill bill = new Bill();
        bill.setApartmentId(apartment.getApartmentId());
        bill.setFeePeriodId(periodId);
        for (FeeType fee : feeTypes) {
            if (fee == null || !fee.isActive()) {
                continue; // Bỏ qua khoản phí đã tạm ngưng (xóa mềm)
            }
            BigDecimal quantity = (extras != null && extras.containsKey(fee.getId()))
                    ? extras.get(fee.getId())
                    : defaultQuantity(apartment, fee);
            BigDecimal unitPrice = fee.getUnitPrice() == null ? BigDecimal.ZERO : fee.getUnitPrice();
            if (quantity != null && quantity.signum() > 0) {
                bill.addDetail(new BillDetail(fee.getId(), quantity, unitPrice));
            }
        }
        return bill;
    }

    /** Số lượng tự suy ra được từ dữ liệu căn hộ. */
    private BigDecimal defaultQuantity(Apartment apartment, FeeType fee) {
        if (!fee.isMandatory()) {
            return BigDecimal.ZERO; // tự nguyện: chỉ tính khi có đăng ký
        }
        String unit = fee.getCalculationUnit() == null
                ? ""
                : fee.getCalculationUnit().trim().toLowerCase(Locale.ROOT);
        String code = fee.getCode() == null
                ? ""
                : fee.getCode().trim().toUpperCase(Locale.ROOT);

        if (unit.startsWith("m2")) {
            return apartment.getAreaM2() == null ? BigDecimal.ZERO : apartment.getAreaM2();
        }
        if (unit.startsWith("xe")) {
            if (code.contains("MOTORBIKE") || code.contains("XM")) {
                return BigDecimal.valueOf(apartment.getMotorbikeCount());
            }
            if (code.contains("CAR") || code.contains("OTO")) {
                return BigDecimal.valueOf(apartment.getCarCount());
            }
            // Nếu là phí xe khác mà không ghi rõ MOTORBIKE/CAR thì tính tổng số xe
            return BigDecimal.valueOf(apartment.getMotorbikeCount() + apartment.getCarCount());
        }
        if (unit.startsWith("hộ") || unit.startsWith("tùy tâm")) {
            return BigDecimal.ONE; // Phí bắt buộc cố định theo hộ hoặc chuyển từ tự nguyện sang bắt buộc
        }
        return BigDecimal.ZERO; // m3, kWh: lấy từ utility_meters / extras
    }

    /** 1-click: lập bảng kê cho mọi căn hộ đang ở (tự động kèm chỉ số điện/nước đã ghi trong kỳ). */
    public int generateBills(FeePeriod period) throws SQLException {
        return generateBills(period, Map.of());
    }

    /**
     * Lập hóa đơn cho các căn hộ chưa có hóa đơn trong kỳ.
     * - Tự động đóng các đợt quá hạn nộp trước khi xử lý.
     * - Nếu kỳ đang PROCESSING: xóa các hóa đơn chưa nộp cũ để tính lại theo đơn giá, trạng thái fee_types
     *   và chỉ số điện/nước (utility_meters) mới nhất.
     * - Nếu kỳ đang OPEN: chỉ tạo thêm cho căn hộ chưa có hóa đơn.
     * - Nếu kỳ đã CLOSED: chặn không cho lập.
     *
     * @param extrasByApartment apartment_id -> (fee_type_id -> số lượng)
     * @return số hóa đơn vừa tạo
     */
    public int generateBills(FeePeriod period, Map<Integer, Map<Integer, BigDecimal>> extrasByApartment)
            throws SQLException {
        autoCloseExpiredPeriods();
        Connection c = DatabaseConnection.getInstance().getConnection();
        String currentStatus = findPeriodStatus(c, period.getId());
        if ("CLOSED".equals(currentStatus)) {
            period.setStatus("CLOSED");
            throw new IllegalStateException("Kỳ thu đã đóng hoặc đã quá hạn nộp, không thể lập thêm hóa đơn.");
        }
        if (currentStatus == null) {
            throw new IllegalStateException("Không tìm thấy đợt thu.");
        }
        period.setStatus(currentStatus);

        // Chỉ lấy các loại phí đang hoạt động (is_active = TRUE)
        List<FeeType> feeTypes = feeDAO.findActiveFeeTypes();
        synchronized (DatabaseConnection.class) {
            boolean autoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                if ("PROCESSING".equals(currentStatus)) {
                    deleteUnpaidBillsOfPeriod(c, period.getId());
                }

                // Tự động nạp chỉ số điện/nước từ bảng utility_meters của kỳ này
                Map<Integer, Map<Integer, BigDecimal>> mergedExtras =
                        loadMeterExtras(c, period.getId(), feeTypes, extrasByApartment);

                int created = 0;
                for (Apartment a : billDAO.findUnbilledApartments(c, period.getId())) {
                    Bill bill = calculate(a, period.getId(), feeTypes,
                            mergedExtras.getOrDefault(a.getApartmentId(), Map.of()));
                    billDAO.insert(c, bill);
                    created++;
                }
                c.commit();
                return created;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(autoCommit);
            }
        }
    }

    /** Đọc chỉ số tiêu thụ từ utility_meters (WATER -> FEE_WATER, ELECTRIC -> FEE_ELECTRIC) và gộp với extras. */
    private Map<Integer, Map<Integer, BigDecimal>> loadMeterExtras(
            Connection c, int periodId, List<FeeType> activeFees,
            Map<Integer, Map<Integer, BigDecimal>> providedExtras) throws SQLException {
        Map<Integer, Map<Integer, BigDecimal>> result = new HashMap<>();
        if (providedExtras != null) {
            for (var entry : providedExtras.entrySet()) {
                result.put(entry.getKey(), new HashMap<>(entry.getValue()));
            }
        }

        Integer waterFeeId = null;
        Integer electricFeeId = null;
        for (FeeType fee : activeFees) {
            if ("FEE_WATER".equals(fee.getCode())) {
                waterFeeId = fee.getId();
            } else if ("FEE_ELECTRIC".equals(fee.getCode())) {
                electricFeeId = fee.getId();
            }
        }
        if (waterFeeId == null && electricFeeId == null) {
            return result; // Cả điện và nước đều đang tạm ngưng
        }

        String sql = "SELECT apartment_id, meter_type, usage_amount FROM utility_meters "
                + "WHERE fee_period_id = ? AND usage_amount > 0";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, periodId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int apartmentId = rs.getInt("apartment_id");
                    String meterType = rs.getString("meter_type");
                    BigDecimal usage = rs.getBigDecimal("usage_amount");
                    Integer feeId = "WATER".equals(meterType) ? waterFeeId
                            : ("ELECTRIC".equals(meterType) ? electricFeeId : null);
                    if (feeId != null && usage != null && usage.signum() > 0) {
                        result.computeIfAbsent(apartmentId, k -> new HashMap<>())
                                .putIfAbsent(feeId, usage);
                    }
                }
            }
        }
        return result;
    }

    /** Lấy trạng thái mới nhất của đợt thu từ database. */
    private String findPeriodStatus(Connection c, int periodId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT status FROM fee_periods WHERE fee_period_id = ?")) {
            ps.setInt(1, periodId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString("status") : null;
            }
        }
    }

    /** Lấy danh sách các đợt thu đang ở trạng thái PROCESSING (đã tự động đóng đợt quá hạn trước). */
    public List<FeePeriod> findProcessingPeriods() throws SQLException {
        autoCloseExpiredPeriods();
        List<FeePeriod> list = new ArrayList<>();
        Connection c = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT fee_period_id, period_name, status FROM fee_periods WHERE status = 'PROCESSING'");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                FeePeriod p = new FeePeriod();
                p.setId(rs.getInt("fee_period_id"));
                p.setName(rs.getString("period_name"));
                p.setStatus(rs.getString("status"));
                list.add(p);
            }
        }
        return list;
    }

    /** Tính toán lại toàn bộ bảng kê cho tất cả các đợt đang PROCESSING. */
    public int recalculateAllProcessingPeriods() throws SQLException {
        int totalUpdated = 0;
        for (FeePeriod period : findProcessingPeriods()) {
            totalUpdated += generateBills(period);
        }
        return totalUpdated;
    }

    /** Xóa chi tiết và hóa đơn CHƯA NỘP của một đợt đang PROCESSING để tính lại. */
    private void deleteUnpaidBillsOfPeriod(Connection c, int periodId) throws SQLException {
        try (PreparedStatement psDetails = c.prepareStatement(
                "DELETE FROM bill_details WHERE bill_id IN ("
                        + "SELECT bill_id FROM bills WHERE fee_period_id = ? AND paid_amount = 0)");
             PreparedStatement psBills = c.prepareStatement(
                "DELETE FROM bills WHERE fee_period_id = ? AND paid_amount = 0")) {
            psDetails.setInt(1, periodId);
            psDetails.executeUpdate();
            psBills.setInt(1, periodId);
            psBills.executeUpdate();
        }
    }
}
