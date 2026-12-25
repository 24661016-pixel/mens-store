package com.example.mens_store.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * MENS QR OFFLINE V9. Produces a VietQR/NAPAS247-to-account payload and renders
 * it locally to a data:image/svg+xml URI. No external QR image request is needed.
 * The order amount and code MUST come from the stored order, never from the URL
 * or client-controlled payment parameters.
 */
public final class VietQrLocalRenderer {
    private VietQrLocalRenderer() { }

    private static String tlv(String tag, String value) {
        if (value == null || !tag.matches("[0-9]{2}") || value.length() > 99 ||
                !StandardCharsets.US_ASCII.newEncoder().canEncode(value)) {
            throw new IllegalArgumentException("VietQR: trường dữ liệu không hợp lệ.");
        }
        return tag + String.format(Locale.ROOT, "%02d", value.length()) + value;
    }

    /** Text encoded inside the QR, using the published NAPAS TLV layout. */
    public static String buildPayload(String bankBin, String account, long amount, String orderCode) {
        return buildPayload(bankBin, account, amount, orderCode, null);
    }

    // MENS_NAMED_QR_V12. Extended memo for compatible banking apps. A null
    // memo keeps the original 25-character order code mode byte for byte.
    static String buildPayload(String bankBin, String account, long amount, String orderCode, String memo) {
        if (bankBin == null || !bankBin.matches("[0-9]{6}") ||
                account == null || !account.matches("[0-9]{6,19}")) {
            throw new IllegalArgumentException("VietQR: cần mã BIN ngân hàng và tài khoản thụ hưởng hợp lệ.");
        }
        // The order reference and legacy memo stay within 25 characters.
        if (amount < 1 || amount > 9_999_999_999_999L ||
                orderCode == null || !orderCode.matches("[A-Za-z0-9 -]{1,25}")) {
            throw new IllegalArgumentException("VietQR: số tiền hoặc mã đơn không hợp lệ.");
        }
        if (memo != null && !memo.matches("[A-Z ]{1,50}")) {
            throw new IllegalArgumentException("Nội dung chuyển khoản không hợp lệ.");
        }
        // 03 is a store label, never a bank account holder. 05 carries the
        // order reference separately; not all apps display it on statements.
        String additional = memo == null ? tlv("08", orderCode)
                : tlv("03", "mens-store") + tlv("05", orderCode) + tlv("08", memo);
        String beneficiary = tlv("00", bankBin) + tlv("01", account);
        String merchant = tlv("00", "A000000727") + tlv("01", beneficiary) + tlv("02", "QRIBFTTA");
        String msg = tlv("00", "01") + tlv("01", "12") + tlv("38", merchant) +
            tlv("53", "704") + tlv("54", Long.toString(amount)) +
            tlv("58", "VN") + tlv("62", additional) + "6304";
        return msg + crc16(msg);
    }

    /** CRC-16/CCITT-FALSE, polynomial 0x1021, init 0xFFFF. */
    static String crc16(String ascii) {
        int crc = 0xFFFF;
        for (byte b : ascii.getBytes(StandardCharsets.US_ASCII)) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                crc = (crc & 0x8000) != 0 ? ((crc << 1) ^ 0x1021) & 0xFFFF : (crc << 1) & 0xFFFF;
            }
        }
        return String.format(Locale.ROOT, "%04X", crc);
    }

    /**
     * Inline SVG uses only coordinates from BitMatrix; no unsanitized text is
     * emitted into the markup. A data URI makes the QR visible immediately on
     * the order receipt even when the customer's browser cannot reach VietQR.
     */
    public static String createDataUri(String bankBin, String account, long amount, String orderCode) {
        return createDataUri(bankBin, account, amount, orderCode, null);
    }

    static String createDataUri(String bankBin, String account, long amount, String orderCode, String memo) {
        String payload = buildPayload(bankBin, account, amount, orderCode, memo);
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 4);
            BitMatrix matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 320, 320, hints);
            int w = matrix.getWidth(), h = matrix.getHeight();
            StringBuilder svg = new StringBuilder(24_000);
            svg.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"320\" height=\"320\" viewBox=\"0 0 ")
               .append(w).append(' ').append(h).append("\" shape-rendering=\"crispEdges\">")
               .append("<rect width=\"100%\" height=\"100%\" fill=\"white\"/>")
               .append("<path fill=\"black\" d=\"");
            // Compress adjacent black modules into horizontal runs.
            for (int y = 0; y < h; y++) {
                int x = 0;
                while (x < w) {
                    if (!matrix.get(x, y)) { x++; continue; }
                    int begin = x;
                    while (x < w && matrix.get(x, y)) x++;
                    int run = x - begin;
                    svg.append('M').append(begin).append(' ').append(y)
                       .append('h').append(run).append("v1h-").append(run).append('z');
                }
            }
            svg.append("\"/></svg>");
            return "data:image/svg+xml;base64," +
                Base64.getEncoder().encodeToString(svg.toString().getBytes(StandardCharsets.UTF_8));
        } catch (WriterException ex) {
            throw new IllegalStateException("Không tạo được mã QR thanh toán.", ex);
        }
    }
}
