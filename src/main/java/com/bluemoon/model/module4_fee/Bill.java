package com.bluemoon.model.module4_fee;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Bảng bills. */
public class Bill {
    private int id;
    private int apartmentId;
    private int feePeriodId;
    private BigDecimal totalAmount = BigDecimal.ZERO;
    private BigDecimal paidAmount = BigDecimal.ZERO;
    private BigDecimal debtAmount = BigDecimal.ZERO;
    private String paymentStatus = "Chưa nộp";
    private final List<BillDetail> details = new ArrayList<>();

    /** Thêm một dòng phí và cộng vào tổng tiền. */
    public void addDetail(BillDetail detail) {
        details.add(detail);
        totalAmount = totalAmount.add(detail.getSubtotal());
        debtAmount = totalAmount.subtract(paidAmount);
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public int getApartmentId() { return apartmentId; }
    public void setApartmentId(int apartmentId) { this.apartmentId = apartmentId; }
    public int getFeePeriodId() { return feePeriodId; }
    public void setFeePeriodId(int feePeriodId) { this.feePeriodId = feePeriodId; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public BigDecimal getPaidAmount() { return paidAmount; }
    public BigDecimal getDebtAmount() { return debtAmount; }
    public String getPaymentStatus() { return paymentStatus; }
    public List<BillDetail> getDetails() { return details; }
}
