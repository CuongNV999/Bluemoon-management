package com.bluemoon.model.module4_fee;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Bảng bill_details. */
public class BillDetail {
    private final int feeTypeId;
    private final BigDecimal quantity;
    private final BigDecimal unitPrice;
    private final BigDecimal subtotal;

    public BillDetail(int feeTypeId, BigDecimal quantity, BigDecimal unitPrice) {
        this.feeTypeId = feeTypeId;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.subtotal = quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
    }

    public int getFeeTypeId() { return feeTypeId; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getSubtotal() { return subtotal; }
}
