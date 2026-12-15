package com.bluemoon.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;

/** Tiện ích định dạng tiền tệ hiển thị trên giao diện theo chuẩn Việt Nam. */
public final class CurrencyUtils {

    private static final DecimalFormatSymbols VI_SYMBOLS;

    static {
        VI_SYMBOLS = new DecimalFormatSymbols();
        VI_SYMBOLS.setGroupingSeparator('.');
        VI_SYMBOLS.setDecimalSeparator(',');
    }

    private CurrencyUtils() {
    }

    /**
     * Định dạng số tiền kèm đơn vị {@code VNĐ}, phân tách hàng nghìn bằng dấu chấm
     * và bỏ {@code .00} nếu là số chẵn (ví dụ {@code 1.696.000 VNĐ}, {@code 1.000,50 VNĐ}).
     */
    public static String formatVnd(BigDecimal amount) {
        return formatNumber(amount) + " VNĐ";
    }

    /**
     * Định dạng số tiền không kèm đơn vị, dùng dấu chấm phân tách hàng nghìn
     * và dấu phẩy cho phần thập phân khi không chẵn.
     */
    public static String formatNumber(BigDecimal amount) {
        if (amount == null) {
            return "0";
        }
        BigDecimal scaled = amount.setScale(2, RoundingMode.HALF_UP);
        boolean whole = scaled.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) == 0;
        DecimalFormat formatter = new DecimalFormat(whole ? "#,##0" : "#,##0.00", VI_SYMBOLS);
        formatter.setGroupingUsed(true);
        return formatter.format(scaled);
    }
}
