package com.bluemoon.model.module2_household;

import java.time.LocalDate;

public class Household {
    private int householdId;
    private String householdCode;
    private int apartmentId;
    private Integer ownerResidentId; // Có thể null
    private LocalDate dateIssued;
    private String status; // 'ACTIVE', 'MOVED', 'TRANSFERRED'

    // Thuộc tính phụ trợ để hiển thị đẹp trên JavaFX TableView (JOIN từ apartments & residents)
    private String roomNumber;
    private String ownerName;
    private int memberCount;

    public Household() {}

    public Household(int householdId, String householdCode, int apartmentId,
                     Integer ownerResidentId, LocalDate dateIssued, String status) {
        this.householdId = householdId;
        this.householdCode = householdCode;
        this.apartmentId = apartmentId;
        this.ownerResidentId = ownerResidentId;
        this.dateIssued = dateIssued;
        this.status = status;
    }

    public int getHouseholdId() { return householdId; }
    public void setHouseholdId(int householdId) { this.householdId = householdId; }

    public String getHouseholdCode() { return householdCode; }
    public void setHouseholdCode(String householdCode) { this.householdCode = householdCode; }

    public int getApartmentId() { return apartmentId; }
    public void setApartmentId(int apartmentId) { this.apartmentId = apartmentId; }

    public Integer getOwnerResidentId() { return ownerResidentId; }
    public void setOwnerResidentId(Integer ownerResidentId) { this.ownerResidentId = ownerResidentId; }

    public LocalDate getDateIssued() { return dateIssued; }
    public void setDateIssued(LocalDate dateIssued) { this.dateIssued = dateIssued; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getRoomNumber() { return roomNumber; }
    public void setRoomNumber(String roomNumber) { this.roomNumber = roomNumber; }

    public String getOwnerName() { return ownerName; }
    public void setOwnerName(String ownerName) { this.ownerName = ownerName; }

    public int getMemberCount() { return memberCount; }
    public void setMemberCount(int memberCount) { this.memberCount = memberCount; }

    @Override
    public String toString() {
        return householdCode + (roomNumber != null ? " - " + roomNumber : "");
    }
}