package com.bluemoon.model;

import java.time.LocalDate;

/** Bảng fee_periods. */
public class FeePeriod {
    private int id;
    private int month;
    private int year;
    private String name;
    private LocalDate dueDate;
    private String status = "OPEN";   // OPEN | PROCESSING | CLOSED

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public int getMonth() { return month; }
    public void setMonth(int month) { this.month = month; }
    public int getYear() { return year; }
    public void setYear(int year) { this.year = year; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    @Override
    public String toString() { return name; }
}
