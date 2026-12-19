package com.bluemoon.model.module2_household;

import java.math.BigDecimal;

public class Apartment {
    private int apartmentId;
    private String roomNumber;
    private int floor;
    private BigDecimal areaM2;
    private int motorbikeCount;
    private int carCount;
    private String status; // 'OCCUPIED', 'VACANT', 'MAINTENANCE'

    public Apartment() {}

    public Apartment(int apartmentId, String roomNumber, int floor, BigDecimal areaM2,
                     int motorbikeCount, int carCount, String status) {
        this.apartmentId = apartmentId;
        this.roomNumber = roomNumber;
        this.floor = floor;
        this.areaM2 = areaM2;
        this.motorbikeCount = motorbikeCount;
        this.carCount = carCount;
        this.status = status;
    }

    public int getApartmentId() { return apartmentId; }
    public void setApartmentId(int apartmentId) { this.apartmentId = apartmentId; }

    public String getRoomNumber() { return roomNumber; }
    public void setRoomNumber(String roomNumber) { this.roomNumber = roomNumber; }

    public int getFloor() { return floor; }
    public void setFloor(int floor) { this.floor = floor; }

    public BigDecimal getAreaM2() { return areaM2; }
    public void setAreaM2(BigDecimal areaM2) { this.areaM2 = areaM2; }

    public int getMotorbikeCount() { return motorbikeCount; }
    public void setMotorbikeCount(int motorbikeCount) { this.motorbikeCount = motorbikeCount; }

    public int getCarCount() { return carCount; }
    public void setCarCount(int carCount) { this.carCount = carCount; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    @Override
    public String toString() {
        return roomNumber + " (Tầng " + floor + " - " + status + ")";
    }
}