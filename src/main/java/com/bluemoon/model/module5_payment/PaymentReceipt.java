package com.bluemoon.model.module5_payment;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A payment receipt and its display-only room and collector details. */
public record PaymentReceipt(
        int receiptId,
        String receiptCode,
        int billId,
        int collectorUserId,
        BigDecimal amountPaid,
        String paymentMethod,
        LocalDate paymentDate,
        String notes,
        String roomNumber,
        String collectorName) {
}
