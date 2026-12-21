package com.bluemoon.model.module6_operations;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Các mô hình dữ liệu dùng chung cho phân hệ Vận hành mở rộng (Điện/Nước, Thẻ xe,
 * Kiểm toán, CMMS, Phản ánh, Tiện ích và Trung tâm Điều hành).
 */
public final class OperationsModels {

    private OperationsModels() {
    }

    public record UtilityMeter(
            int meterId,
            int apartmentId,
            String roomNumber,
            int feePeriodId,
            String periodName,
            String meterType,
            BigDecimal prevReading,
            BigDecimal currReading,
            BigDecimal usageAmount,
            BigDecimal avgPrev3,
            boolean anomaly,
            String anomalyNote,
            boolean syncedToBill,
            String recordedBy,
            LocalDateTime recordedAt
    ) {
    }

    public record Vehicle(
            int vehicleId,
            int apartmentId,
            String roomNumber,
            String vehicleType,
            String plateNumber,
            String cardCode,
            String ownerName,
            String status,
            LocalDate registeredDate,
            String notes
    ) {
    }

    public record AuditLog(
            int logId,
            String actorUsername,
            String actorRole,
            String actionType,
            String targetEntity,
            String targetId,
            String detail,
            LocalDateTime createdAt
    ) {
    }

    public record ResidentFeedback(
            int feedbackId,
            String ticketCode,
            int apartmentId,
            String roomNumber,
            String residentName,
            String category,
            String title,
            String description,
            String priority,
            String status,
            String assignedStaff,
            String resolutionNote,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
    }

    public record UtilityBooking(
            int bookingId,
            String bookingCode,
            int apartmentId,
            String roomNumber,
            String residentName,
            String facilityName,
            LocalDate bookingDate,
            String timeSlot,
            String status,
            String notes,
            LocalDateTime createdAt
    ) {
    }

    public record MaintenanceTask(
            int taskId,
            String equipmentName,
            String systemGroup,
            String scheduleCycle,
            LocalDate nextDueDate,
            BigDecimal estimatedCost,
            String assignee,
            String status,
            String notes
    ) {
    }

    public record BuildingAnnouncement(
            int announcementId,
            String title,
            String category,
            String content,
            boolean pinned,
            String publishedBy,
            LocalDateTime publishedAt
    ) {
    }

    public record FloorApartmentCard(
            int apartmentId,
            String roomNumber,
            int floor,
            BigDecimal areaM2,
            String apartmentStatus,
            String ownerName,
            int residentCount,
            int motorbikeCount,
            int carCount,
            Integer latestBillId,
            String latestPeriodName,
            LocalDate latestDueDate,
            BigDecimal latestTotal,
            BigDecimal latestPaid,
            BigDecimal latestDebt,
            String paymentStatus
    ) {
    }

    public record DebtAgingRow(
            int billId,
            String roomNumber,
            String ownerName,
            String periodName,
            LocalDate dueDate,
            BigDecimal debtAmount,
            long daysOverdue,
            String agingBucket
    ) {
    }

    public record ExpiringResidenceRow(
            int residentId,
            String fullName,
            String roomNumber,
            String changeType,
            LocalDate endDate,
            long daysRemaining,
            String reason
    ) {
    }

    public record BriefingSummary(
            int expiringTemporaryCount,
            int overdue1To15Count,
            int overdue16To30Count,
            int overdueOver30Count,
            BigDecimal totalDebt,
            int pendingFeedbackCount,
            int pendingBookingCount,
            int dueMaintenanceCount,
            int vacantApartmentCount
    ) {
    }

    public record ResidentAccount(
            int accountId,
            int apartmentId,
            String roomNumber,
            String username,
            String fullName,
            String phone,
            String status,
            LocalDateTime createdAt
    ) {
    }

    public record ResidentMonthlyBill(
            int billId,
            int feePeriodId,
            String periodName,
            int month,
            int year,
            LocalDate dueDate,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal debtAmount,
            String paymentStatus
    ) {
    }
}
