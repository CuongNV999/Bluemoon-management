package com.bluemoon.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CurrencyUtilsTest {

    @Test
    void formatsWholeAndFractionalAmountsInVietnameseStyle() {
        assertEquals("0 VNĐ", CurrencyUtils.formatVnd(null));
        assertEquals("0 VNĐ", CurrencyUtils.formatVnd(new BigDecimal("0.00")));
        assertEquals("999 VNĐ", CurrencyUtils.formatVnd(new BigDecimal("999.00")));
        assertEquals("1.696.000 VNĐ", CurrencyUtils.formatVnd(new BigDecimal("1696000.00")));
        assertEquals("1.000,50 VNĐ", CurrencyUtils.formatVnd(new BigDecimal("1000.5")));
        assertEquals("1.234,05 VNĐ", CurrencyUtils.formatVnd(new BigDecimal("1234.05")));
        assertEquals("1.696.000", CurrencyUtils.formatNumber(new BigDecimal("1696000.00")));
    }
}
