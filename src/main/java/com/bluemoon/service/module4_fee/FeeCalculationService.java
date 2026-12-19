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
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/**
 * Tổng tiền = diện tích * đơn giá (các phí theo m2) + số xe máy * đơn giá + số ô tô * đơn giá
 *           + các phí cố định theo hộ + tiền điện/nước + khoản tự nguyện.
 */
public class FeeCalculationService {

    private final FeeDAO feeDAO = new FeeDAO();
    private final BillDAO billDAO = new BillDAO();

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
            BigDecimal quantity = extras.containsKey(fee.getId())
                    ? extras.get(fee.getId())
                    : defaultQuantity(apartment, fee);
            if (quantity.signum() > 0) {
                bill.addDetail(new BillDetail(fee.getId(), quantity, fee.getUnitPrice()));
            }
        }
        return bill;
    }

    /** Số lượng tự suy ra được từ dữ liệu căn hộ. */
    private BigDecimal defaultQuantity(Apartment apartment, FeeType fee) {
        if (!fee.isMandatory()) {
            return BigDecimal.ZERO;                       // tự nguyện: chỉ tính khi có đăng ký
        }
        String unit = fee.getCalculationUnit();
        if (unit.startsWith("m2")) {
            return apartment.getAreaM2();
        }
        if (unit.startsWith("xe")) {
            if (fee.getCode().contains("MOTORBIKE")) return BigDecimal.valueOf(apartment.getMotorbikeCount());
            if (fee.getCode().contains("CAR")) return BigDecimal.valueOf(apartment.getCarCount());
            return BigDecimal.ZERO;
        }
        if (unit.startsWith("hộ")) {
            return BigDecimal.ONE;
        }
        return BigDecimal.ZERO;                           // m3, kWh: cần chỉ số tiêu thụ
    }

    /** 1-click: lập bảng kê cho mọi căn hộ đang ở, chưa nhập điện/nước và tự nguyện. */
    public int generateBills(FeePeriod period) throws SQLException {
        return generateBills(period, Map.of());
    }

    /**
     * Lập hóa đơn cho các căn hộ chưa có hóa đơn trong kỳ.
     *
     * @param extrasByApartment apartment_id -> (fee_type_id -> số lượng)
     * @return số hóa đơn vừa tạo
     */
    public int generateBills(FeePeriod period, Map<Integer, Map<Integer, BigDecimal>> extrasByApartment)
            throws SQLException {
        if ("CLOSED".equals(period.getStatus())) {
            throw new IllegalStateException("Kỳ thu đã đóng, không thể lập thêm hóa đơn.");
        }
        List<FeeType> feeTypes = feeDAO.findAllFeeTypes();
        Connection c = DatabaseConnection.getInstance().getConnection();
        synchronized (DatabaseConnection.class) {
            boolean autoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int created = 0;
                for (Apartment a : billDAO.findUnbilledApartments(c, period.getId())) {
                    Bill bill = calculate(a, period.getId(), feeTypes,
                            extrasByApartment.getOrDefault(a.getApartmentId(), Map.of()));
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
}
