package com.rentwear.payment;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.rentwear.config.TimeConfig;

/**
 * Ký link thanh toán và kiểm chữ ký IPN/return của VNPay (contract 8.5). Không SDK, không gọi mạng.
 * Chuỗi ký: tham số xếp theo tên A→Z, bỏ giá trị rỗng, {@code tên=URLEncoder.encode(giá trị, US_ASCII)} nối bằng
 * {@code &} (giống code mẫu Java của VNPay); chữ ký = HMAC-SHA512 hex chữ thường.
 */
@Component
public class VnPaySigner {
    private static final DateTimeFormatter VNPAY_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
            .withZone(TimeConfig.VIETNAM);

    private final VnPayProperties props;
    private final String returnUrl;

    public VnPaySigner(VnPayProperties props, @Value("${app.public-base-url}") String publicBaseUrl) {
        this.props = props;
        this.returnUrl = publicBaseUrl + "/api/payments/vnpay/return";
    }

    /**
     * Link sang trang VNPay. Dựng hoàn toàn từ dòng payment (createdAt → vnp_CreateDate, expiresAt → vnp_ExpireDate)
     * nên gọi lại với cùng IP ra đúng link cũ. Không lưu vào checkout_url: link dài hơn 500 ký tự của cột.
     */
    String checkoutUrl(Payment p, String ipAddr) {
        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Version", "2.1.0");
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", props.tmnCode());
        params.put("vnp_Amount", String.valueOf(p.getAmount() * 100));
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", String.valueOf(p.getProviderOrderCode()));
        params.put("vnp_OrderInfo", "Thanh toan don " + p.getDescription());
        params.put("vnp_OrderType", "other");
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", returnUrl);
        params.put("vnp_IpAddr", ipAddr);
        params.put("vnp_CreateDate", VNPAY_TIME.format(p.getCreatedAt()));
        params.put("vnp_ExpireDate", VNPAY_TIME.format(p.getExpiresAt()));
        String query = query(params);
        return props.payUrl() + "?" + query + "&vnp_SecureHash=" + hmac(query);
    }

    /** Ký lại mọi tham số vnp_* trừ vnp_SecureHash, vnp_SecureHashType (Spring đã giải mã nên encode lại). */
    boolean verify(Map<String, String> params) {
        String given = params.get("vnp_SecureHash");
        if (given == null || !props.isConfigured()) {
            return false;
        }
        Map<String, String> signed = new TreeMap<>();
        params.forEach((k, v) -> {
            if (k.startsWith("vnp_") && !k.equals("vnp_SecureHash") && !k.equals("vnp_SecureHashType")) {
                signed.put(k, v);
            }
        });
        return MessageDigest.isEqual(hmac(query(signed)).getBytes(StandardCharsets.US_ASCII),
                given.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
    }

    /** params đã xếp theo tên (TreeMap). */
    static String query(Map<String, String> params) {
        return params.entrySet().stream()
                .filter(e -> e.getValue() != null && !e.getValue().isEmpty())
                .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.US_ASCII))
                .collect(Collectors.joining("&"));
    }

    String hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(props.hashSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** vnp_IpAddr: giá trị đầu của X-Forwarded-For (Render đứng sau proxy), không có thì remoteAddr. */
    static String clientIp(String forwardedFor, String remoteAddr) {
        String ip = forwardedFor == null || forwardedFor.isBlank() ? remoteAddr : forwardedFor.split(",")[0].trim();
        return "0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip) ? "127.0.0.1" : ip;
    }
}
