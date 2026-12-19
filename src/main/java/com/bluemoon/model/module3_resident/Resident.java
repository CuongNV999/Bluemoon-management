package com.bluemoon.model.module3_resident;

import java.time.LocalDate;
import java.time.Period;

/**
 * Thực thể Cư dân / Nhân khẩu (ánh xạ từ bảng residents).
 */
public class Resident {
    private int residentId;
    private Integer householdId;
    private String fullName;
    private LocalDate dob;
    private String gender;
    private String idCard;
    private String relationWithOwner;
    private String phone;
    private String hometown;
    private String occupation;
    private String status;

    // Thuộc tính phụ trợ lấy từ JOIN households và apartments để hiển thị trên UI
    private String householdCode;
    private String roomNumber;

    public Resident() {
    }

    public Resident(int residentId, Integer householdId, String fullName, LocalDate dob,
                    String gender, String idCard, String relationWithOwner,
                    String phone, String hometown, String occupation, String status) {
        this.residentId = residentId;
        this.householdId = householdId;
        this.fullName = fullName;
        this.dob = dob;
        this.gender = gender;
        this.idCard = idCard;
        this.relationWithOwner = relationWithOwner;
        this.phone = phone;
        this.hometown = hometown;
        this.occupation = occupation;
        this.status = status;
    }

    public int getResidentId() {
        return residentId;
    }

    public void setResidentId(int residentId) {
        this.residentId = residentId;
    }

    public Integer getHouseholdId() {
        return householdId;
    }

    public void setHouseholdId(Integer householdId) {
        this.householdId = householdId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public LocalDate getDob() {
        return dob;
    }

    public void setDob(LocalDate dob) {
        this.dob = dob;
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public String getIdCard() {
        return idCard;
    }

    public void setIdCard(String idCard) {
        this.idCard = idCard;
    }

    public String getRelationWithOwner() {
        return relationWithOwner;
    }

    public void setRelationWithOwner(String relationWithOwner) {
        this.relationWithOwner = relationWithOwner;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getHometown() {
        return hometown;
    }

    public void setHometown(String hometown) {
        this.hometown = hometown;
    }

    public String getOccupation() {
        return occupation;
    }

    public void setOccupation(String occupation) {
        this.occupation = occupation;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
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

    /** Tính tuổi hiện tại dựa trên ngày sinh. */
    public Integer getAge() {
        if (dob == null) {
            return null;
        }
        return Period.between(dob, LocalDate.now()).getYears();
    }

    @Override
    public String toString() {
        String room = roomNumber != null ? " - " + roomNumber : "";
        return fullName + room + (idCard != null && !idCard.isBlank() ? " (" + idCard + ")" : "");
    }
}
