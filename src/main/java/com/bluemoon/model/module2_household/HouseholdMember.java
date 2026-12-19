package com.bluemoon.model.module2_household;

import java.time.LocalDate;

/**
 * Đại diện cho thành viên trong một sổ hộ khẩu (ánh xạ từ bảng residents).
 */
public class HouseholdMember {
    private int residentId;
    private Integer householdId;
    private String fullName;
    private LocalDate dob;
    private String gender;
    private String idCard;
    private String relationWithOwner;
    private String phone;
    private String status; // 'Thường trú', 'Tạm trú', 'Tạm vắng', 'Đã chuyển đi', 'Đã qua đời'

    public HouseholdMember() {}

    public HouseholdMember(int residentId, Integer householdId, String fullName, LocalDate dob,
                           String gender, String idCard, String relationWithOwner,
                           String phone, String status) {
        this.residentId = residentId;
        this.householdId = householdId;
        this.fullName = fullName;
        this.dob = dob;
        this.gender = gender;
        this.idCard = idCard;
        this.relationWithOwner = relationWithOwner;
        this.phone = phone;
        this.status = status;
    }

    public int getResidentId() { return residentId; }
    public void setResidentId(int residentId) { this.residentId = residentId; }

    public Integer getHouseholdId() { return householdId; }
    public void setHouseholdId(Integer householdId) { this.householdId = householdId; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public LocalDate getDob() { return dob; }
    public void setDob(LocalDate dob) { this.dob = dob; }

    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }

    public String getIdCard() { return idCard; }
    public void setIdCard(String idCard) { this.idCard = idCard; }

    public String getRelationWithOwner() { return relationWithOwner; }
    public void setRelationWithOwner(String relationWithOwner) { this.relationWithOwner = relationWithOwner; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    @Override
    public String toString() {
        return fullName + " (" + relationWithOwner + ")";
    }
}