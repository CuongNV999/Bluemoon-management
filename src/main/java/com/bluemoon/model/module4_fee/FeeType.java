package com.bluemoon.model.module4_fee;

import java.math.BigDecimal;

/** Bảng fee_types. */
public class FeeType {
    private int id;
    private String code;
    private String name;
    private String category;          // 'Bắt buộc' | 'Tự nguyện'
    private String calculationUnit;   // 'm2/tháng', 'xe/tháng', 'hộ/tháng', 'm3', ...
    private BigDecimal unitPrice = BigDecimal.ZERO;
    private boolean mandatory = true;
    private boolean active = true;

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getCalculationUnit() { return calculationUnit; }
    public void setCalculationUnit(String unit) { this.calculationUnit = unit; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    public boolean isMandatory() { return mandatory; }
    public void setMandatory(boolean mandatory) { this.mandatory = mandatory; }

    @Override
    public String toString() { return name; }
}
