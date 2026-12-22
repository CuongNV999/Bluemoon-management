package com.bluemoon.model.module3_resident;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Thực thể Biến động nhân khẩu (ánh xạ từ bảng demographic_changes).
 */
public class DemographicChange {
    private int changeId;
    private int residentId;
    private int householdId;
    private String changeType; // 'Tạm trú', 'Tạm vắng', 'Chuyển đi', 'Tách hộ', 'Khai tử'
    private LocalDate startDate;
    private LocalDate endDate;
    private String reason;
    private String destinationAddress;
    private LocalDateTime createdAt;

    // Thuộc tính phụ trợ từ JOIN phục vụ hiển thị
    private String residentName;
    private String householdCode;
    private String roomNumber;
    private boolean cancelled;

    public boolean isCancelled() {
        return cancelled;
    }

    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    public DemographicChange() {
    }

    public DemographicChange(int changeId, int residentId, int householdId, String changeType,
                             LocalDate startDate, LocalDate endDate, String reason,
                             String destinationAddress, LocalDateTime createdAt) {
        this.changeId = changeId;
        this.residentId = residentId;
        this.householdId = householdId;
        this.changeType = changeType;
        this.startDate = startDate;
        this.endDate = endDate;
        this.reason = reason;
        this.destinationAddress = destinationAddress;
        this.createdAt = createdAt;
    }

    public int getChangeId() {
        return changeId;
    }

    public void setChangeId(int changeId) {
        this.changeId = changeId;
    }

    public int getResidentId() {
        return residentId;
    }

    public void setResidentId(int residentId) {
        this.residentId = residentId;
    }

    public int getHouseholdId() {
        return householdId;
    }

    public void setHouseholdId(int householdId) {
        this.householdId = householdId;
    }

    public String getChangeType() {
        return changeType;
    }

    public void setChangeType(String changeType) {
        this.changeType = changeType;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getDestinationAddress() {
        return destinationAddress;
    }

    public void setDestinationAddress(String destinationAddress) {
        this.destinationAddress = destinationAddress;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public String getResidentName() {
        return residentName;
    }

    public void setResidentName(String residentName) {
        this.residentName = residentName;
    }

    public String getHouseholdCode() {
        return householdCode;
    }

    public void setHouseholdCode(String householdCode) {
        this.householdCode = householdCode;
    }

    public String getRoomNumber() {
        return roomNumber;
    }

    public void setRoomNumber(String roomNumber) {
        this.roomNumber = roomNumber;
    }

    @Override
    public String toString() {
        return changeType + (residentName != null ? " - " + residentName : "");
    }
}
