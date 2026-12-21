package com.bluemoon.util;

import javafx.scene.image.Image;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Sinh payload chuẩn VietQR (EMVCo + CRC-16/CCITT-FALSE) và mã hóa thành ma trận QR Code
 * (ISO/IEC 18004, Phiên bản 1–9, Byte mode, mức sửa lỗi L) bằng Java thuần để nhúng vào JavaFX, PDF và Web.
 */
public final class QrCodeGenerator {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");

    // Version spec (1..9, EC Level L): {size, dataCodewordsPerBlock, ecPerBlock, numBlocks, remainderBits}
    private static final int[][] VERSION_SPECS = {
            null,
            {21, 19, 7, 1, 0},
            {25, 34, 10, 1, 7},
            {29, 55, 15, 1, 7},
            {33, 80, 20, 1, 7},
            {37, 108, 26, 1, 7},
            {41, 68, 18, 2, 7},
            {45, 78, 20, 2, 0},
            {49, 97, 24, 2, 0},
            {53, 116, 30, 2, 0}
    };

    private static final int[][] ALIGNMENT_POSITIONS = {
            null,
            {},
            {6, 18},
            {6, 22},
            {6, 26},
            {6, 30},
            {6, 34},
            {6, 22, 38},
            {6, 24, 42},
            {6, 26, 46}
    };

    private static final int[] EXP = new int[512];
    private static final int[] LOG = new int[256];

    static {
        int x = 1;
        for (int i = 0; i < 255; i++) {
            EXP[i] = x;
            EXP[i + 255] = x;
            LOG[x] = i;
            x <<= 1;
            if ((x & 0x100) != 0) {
                x ^= 0x11D;
            }
        }
    }

    private QrCodeGenerator() {
    }

    /** Tạo chuỗi payload VietQR chuẩn EMVCo (NAPAS 247) kèm CRC-16 ở cuối. */
    public static String buildVietQrPayload(String bankBin, String accountNo, BigDecimal amount, String purpose) {
        String bin = sanitizeAscii(bankBin == null || bankBin.isBlank() ? "970436" : bankBin);
        String acc = sanitizeAscii(accountNo == null || accountNo.isBlank() ? "0123456789" : accountNo);
        String msg = sanitizeAscii(purpose == null ? "BLUEMOON FEE" : purpose);
        if (msg.length() > 50) {
            msg = msg.substring(0, 50);
        }

        String recipientInfo = tlv("00", "A000000727")
                + tlv("01", tlv("00", bin) + tlv("01", acc))
                + tlv("02", "QRIBFTTA");

        StringBuilder sb = new StringBuilder();
        sb.append(tlv("00", "01"));
        sb.append(tlv("01", amount != null && amount.signum() > 0 ? "12" : "11"));
        sb.append(tlv("38", recipientInfo));
        sb.append(tlv("53", "704"));
        if (amount != null && amount.signum() > 0) {
            sb.append(tlv("54", amount.setScale(0, java.math.RoundingMode.HALF_UP).toPlainString()));
        }
        sb.append(tlv("58", "VN"));
        if (!msg.isEmpty()) {
            sb.append(tlv("62", tlv("08", msg)));
        }
        sb.append("6304");
        sb.append(crc16Ccitt(sb.toString().getBytes(StandardCharsets.US_ASCII)));
        return sb.toString();
    }

    private static String tlv(String tag, String value) {
        return tag + String.format(Locale.ROOT, "%02d", value.length()) + value;
    }

    public static String crc16Ccitt(byte[] bytes) {
        int crc = 0xFFFF;
        for (byte b : bytes) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                crc = (crc & 0x8000) != 0 ? ((crc << 1) ^ 0x1021) : (crc << 1);
                crc &= 0xFFFF;
            }
        }
        return String.format(Locale.ROOT, "%04X", crc);
    }

    private static String sanitizeAscii(String raw) {
        String norm = Normalizer.normalize(raw, Normalizer.Form.NFD);
        String noAccent = DIACRITICS.matcher(norm).replaceAll("")
                .replace('đ', 'd').replace('Đ', 'D');
        return noAccent.replaceAll("[^A-Za-z0-9 ._-]", "").trim();
    }

    /** Mã hóa chuỗi thành ma trận QR (true = ô đen, false = ô trắng). */
    public static boolean[][] encode(String content) {
        byte[] data = (content == null ? "" : content).getBytes(StandardCharsets.UTF_8);
        int version = selectVersion(data.length);
        int[] spec = VERSION_SPECS[version];
        int size = spec[0];
        int dataPerBlock = spec[1];
        int ecPerBlock = spec[2];
        int numBlocks = spec[3];
        int remainderBits = spec[4];
        int totalDataCodewords = dataPerBlock * numBlocks;

        // Bitstream: Mode 0100 + 8-bit length + UTF-8 bytes + terminator + pad bytes
        List<Integer> bits = new ArrayList<>(totalDataCodewords * 8);
        appendBits(bits, 0b0100, 4);
        appendBits(bits, data.length, 8);
        for (byte b : data) {
            appendBits(bits, b & 0xFF, 8);
        }
        int maxDataBits = totalDataCodewords * 8;
        int termLen = Math.min(4, maxDataBits - bits.size());
        appendBits(bits, 0, termLen);
        while (bits.size() % 8 != 0) {
            bits.add(0);
        }
        int padIdx = 0;
        while (bits.size() < maxDataBits) {
            appendBits(bits, (padIdx++ % 2 == 0) ? 0xEC : 0x11, 8);
        }

        byte[] allData = new byte[totalDataCodewords];
        for (int i = 0; i < totalDataCodewords; i++) {
            int val = 0;
            for (int b = 0; b < 8; b++) {
                val = (val << 1) | bits.get(i * 8 + b);
            }
            allData[i] = (byte) val;
        }

        byte[][] dataBlocks = new byte[numBlocks][dataPerBlock];
        byte[][] ecBlocks = new byte[numBlocks][ecPerBlock];
        for (int blk = 0; blk < numBlocks; blk++) {
            System.arraycopy(allData, blk * dataPerBlock, dataBlocks[blk], 0, dataPerBlock);
            ecBlocks[blk] = reedSolomon(dataBlocks[blk], ecPerBlock);
        }

        List<Integer> finalBits = new ArrayList<>();
        for (int col = 0; col < dataPerBlock; col++) {
            for (int blk = 0; blk < numBlocks; blk++) {
                appendBits(finalBits, dataBlocks[blk][col] & 0xFF, 8);
            }
        }
        for (int col = 0; col < ecPerBlock; col++) {
            for (int blk = 0; blk < numBlocks; blk++) {
                appendBits(finalBits, ecBlocks[blk][col] & 0xFF, 8);
            }
        }
        for (int i = 0; i < remainderBits; i++) {
            finalBits.add(0);
        }

        boolean[][] isFunction = new boolean[size][size];
        boolean[][] base = new boolean[size][size];
        drawFunctionPatterns(base, isFunction, version);
        placeDataBits(base, isFunction, finalBits);

        int bestMask = 0;
        int bestPenalty = Integer.MAX_VALUE;
        boolean[][] bestMatrix = null;
        for (int mask = 0; mask < 8; mask++) {
            boolean[][] candidate = copyMatrix(base);
            applyMask(candidate, isFunction, mask);
            drawFormatBits(candidate, mask);
            int penalty = computePenalty(candidate);
            if (penalty < bestPenalty) {
                bestPenalty = penalty;
                bestMask = mask;
                bestMatrix = candidate;
            }
        }
        if (bestMatrix == null) {
            bestMatrix = copyMatrix(base);
            applyMask(bestMatrix, isFunction, bestMask);
            drawFormatBits(bestMatrix, bestMask);
        }
        return bestMatrix;
    }

    /** Vẽ QR ra JavaFX Image có viền trắng quiet-zone 4 ô để quét dễ dàng. */
    public static Image toFxImage(String content, int moduleSizePx) {
        boolean[][] matrix = encode(content);
        int quiet = 3;
        int dim = (matrix.length + quiet * 2) * moduleSizePx;
        WritableImage img = new WritableImage(dim, dim);
        PixelWriter pw = img.getPixelWriter();
        Color dark = Color.web("#0f172a");
        Color light = Color.WHITE;
        for (int y = 0; y < dim; y++) {
            int mr = (y / moduleSizePx) - quiet;
            for (int x = 0; x < dim; x++) {
                int mc = (x / moduleSizePx) - quiet;
                boolean isDark = mr >= 0 && mr < matrix.length && mc >= 0 && mc < matrix.length && matrix[mr][mc];
                pw.setColor(x, y, isDark ? dark : light);
            }
        }
        return img;
    }

    /** Tạo chuỗi SVG cho Web Cổng Cư Dân. */
    public static String toSvg(String content, int sizePx) {
        boolean[][] matrix = encode(content);
        int quiet = 3;
        int n = matrix.length + quiet * 2;
        StringBuilder sb = new StringBuilder();
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ").append(n).append(" ").append(n)
                .append("\" width=\"").append(sizePx).append("\" height=\"").append(sizePx)
                .append("\" shape-rendering=\"crispEdges\">")
                .append("<rect width=\"").append(n).append("\" height=\"").append(n).append("\" fill=\"#ffffff\"/>")
                .append("<path fill=\"#0f172a\" d=\"");
        for (int r = 0; r < matrix.length; r++) {
            for (int c = 0; c < matrix.length; c++) {
                if (matrix[r][c]) {
                    sb.append("M").append(c + quiet).append(",").append(r + quiet).append("h1v1h-1z");
                }
            }
        }
        sb.append("\"/></svg>");
        return sb.toString();
    }

    private static int selectVersion(int byteCount) {
        for (int v = 1; v < VERSION_SPECS.length; v++) {
            int capBytes = (VERSION_SPECS[v][1] * VERSION_SPECS[v][3]) - 2;
            if (byteCount <= capBytes) {
                return v;
            }
        }
        throw new IllegalArgumentException("Nội dung QR vượt quá giới hạn phiên bản 9 (" + byteCount + " bytes)");
    }

    private static void appendBits(List<Integer> list, int val, int count) {
        for (int i = count - 1; i >= 0; i--) {
            list.add((val >>> i) & 1);
        }
    }

    private static byte[] reedSolomon(byte[] data, int ecCount) {
        int[] gen = rsGeneratorPoly(ecCount);
        int[] rem = new int[ecCount];
        for (byte b : data) {
            int factor = (b & 0xFF) ^ rem[0];
            System.arraycopy(rem, 1, rem, 0, ecCount - 1);
            rem[ecCount - 1] = 0;
            for (int i = 0; i < ecCount; i++) {
                rem[i] ^= gfMul(gen[i], factor);
            }
        }
        byte[] out = new byte[ecCount];
        for (int i = 0; i < ecCount; i++) {
            out[i] = (byte) rem[i];
        }
        return out;
    }

    private static int[] rsGeneratorPoly(int degree) {
        int[] poly = new int[degree];
        poly[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < poly.length; j++) {
                poly[j] = gfMul(poly[j], root);
                if (j + 1 < poly.length) {
                    poly[j] ^= poly[j + 1];
                }
            }
            root = gfMul(root, 2);
        }
        return poly;
    }

    private static int gfMul(int a, int b) {
        if (a == 0 || b == 0) {
            return 0;
        }
        return EXP[LOG[a] + LOG[b]];
    }

    private static void drawFunctionPatterns(boolean[][] m, boolean[][] fn, int version) {
        int size = m.length;
        // Timing patterns
        for (int i = 0; i < size; i++) {
            setFn(m, fn, 6, i, i % 2 == 0);
            setFn(m, fn, i, 6, i % 2 == 0);
        }
        // Finder patterns
        drawFinder(m, fn, 0, 0);
        drawFinder(m, fn, size - 7, 0);
        drawFinder(m, fn, 0, size - 7);
        // Alignment patterns
        int[] align = ALIGNMENT_POSITIONS[version];
        for (int ay : align) {
            for (int ax : align) {
                if ((ax == 6 && ay == 6) || (ax == 6 && ay >= size - 8) || (ay == 6 && ax >= size - 8)) {
                    continue;
                }
                for (int dy = -2; dy <= 2; dy++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        setFn(m, fn, ay + dy, ax + dx, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
                    }
                }
            }
        }
        // Reserve format areas + dark module
        for (int i = 0; i <= 8; i++) {
            if (i != 6) {
                fn[8][i] = true;
                fn[i][8] = true;
            }
        }
        for (int i = size - 8; i < size; i++) {
            fn[8][i] = true;
            fn[i][8] = true;
        }
        setFn(m, fn, size - 8, 8, true);

        // Version info (V7+)
        if (version >= 7) {
            int rem = version;
            for (int i = 0; i < 12; i++) {
                rem = (rem << 1) ^ (((rem >>> 11) & 1) * 0x1F25);
            }
            int bits = (version << 12) | rem;
            for (int i = 0; i < 18; i++) {
                boolean bit = ((bits >>> i) & 1) != 0;
                int a = size - 11 + (i % 3);
                int b = i / 3;
                setFn(m, fn, a, b, bit);
                setFn(m, fn, b, a, bit);
            }
        }
    }

    private static void drawFinder(boolean[][] m, boolean[][] fn, int top, int left) {
        int size = m.length;
        for (int dr = -1; dr <= 7; dr++) {
            for (int dc = -1; dc <= 7; dc++) {
                int r = top + dr;
                int c = left + dc;
                if (r >= 0 && r < size && c >= 0 && c < size) {
                    int dist = Math.max(Math.abs(dr - 3), Math.abs(dc - 3));
                    setFn(m, fn, r, c, dist != 2 && dist != 4);
                }
            }
        }
    }

    private static void setFn(boolean[][] m, boolean[][] fn, int r, int c, boolean val) {
        m[r][c] = val;
        fn[r][c] = true;
    }

    private static void placeDataBits(boolean[][] m, boolean[][] fn, List<Integer> bits) {
        int size = m.length;
        int bitIdx = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) {
                right = 5;
            }
            for (int vert = 0; vert < size; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - vert : vert;
                    if (!fn[y][x] && bitIdx < bits.size()) {
                        m[y][x] = bits.get(bitIdx++) != 0;
                    }
                }
            }
        }
    }

    private static void applyMask(boolean[][] m, boolean[][] fn, int mask) {
        int n = m.length;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                if (fn[y][x]) {
                    continue;
                }
                boolean inv = switch (mask) {
                    case 0 -> (x + y) % 2 == 0;
                    case 1 -> y % 2 == 0;
                    case 2 -> x % 3 == 0;
                    case 3 -> (x + y) % 3 == 0;
                    case 4 -> (x / 3 + y / 2) % 2 == 0;
                    case 5 -> (x * y) % 2 + (x * y) % 3 == 0;
                    case 6 -> ((x * y) % 2 + (x * y) % 3) % 2 == 0;
                    case 7 -> ((x + y) % 2 + (x * y) % 3) % 2 == 0;
                    default -> false;
                };
                if (inv) {
                    m[y][x] = !m[y][x];
                }
            }
        }
    }

    private static void drawFormatBits(boolean[][] m, int mask) {
        int n = m.length;
        int data = (0b01 << 3) | mask; // EC Level L = 01
        int rem = data;
        for (int i = 0; i < 10; i++) {
            rem = (rem << 1) ^ (((rem >>> 9) & 1) * 0x537);
        }
        int bits = ((data << 10) | rem) ^ 0x5412;
        for (int i = 0; i <= 5; i++) {
            m[8][i] = ((bits >>> i) & 1) != 0;
        }
        m[8][7] = ((bits >>> 6) & 1) != 0;
        m[8][8] = ((bits >>> 7) & 1) != 0;
        m[7][8] = ((bits >>> 8) & 1) != 0;
        for (int i = 9; i < 15; i++) {
            m[14 - i][8] = ((bits >>> i) & 1) != 0;
        }
        for (int i = 0; i < 8; i++) {
            m[8][n - 1 - i] = ((bits >>> i) & 1) != 0;
        }
        for (int i = 8; i < 15; i++) {
            m[n - 15 + i][8] = ((bits >>> i) & 1) != 0;
        }
    }

    private static int computePenalty(boolean[][] m) {
        int n = m.length;
        int penalty = 0;
        for (int y = 0; y < n; y++) {
            int runX = 0, runY = 0;
            boolean lastX = false, lastY = false;
            for (int x = 0; x < n; x++) {
                if (x == 0 || m[y][x] != lastX) {
                    runX = 1;
                    lastX = m[y][x];
                } else if (++runX == 5) {
                    penalty += 3;
                } else if (runX > 5) {
                    penalty++;
                }
                if (x == 0 || m[x][y] != lastY) {
                    runY = 1;
                    lastY = m[x][y];
                } else if (++runY == 5) {
                    penalty += 3;
                } else if (runY > 5) {
                    penalty++;
                }
            }
        }
        for (int y = 0; y < n - 1; y++) {
            for (int x = 0; x < n - 1; x++) {
                boolean c = m[y][x];
                if (c == m[y][x + 1] && c == m[y + 1][x] && c == m[y + 1][x + 1]) {
                    penalty += 3;
                }
            }
        }
        return penalty;
    }

    private static boolean[][] copyMatrix(boolean[][] src) {
        boolean[][] out = new boolean[src.length][];
        for (int i = 0; i < src.length; i++) {
            out[i] = Arrays.copyOf(src[i], src[i].length);
        }
        return out;
    }
}
