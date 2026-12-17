package com.rentwear.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

/** Chữ ký mẫu ở contract 8.5 (tính bằng Python, khóa giả). */
class VnPaySignerTest {
    static final String SECRET = "TESTSECRETTESTSECRETTESTSECRET12";
    static final String PAY_URL = "https://sandbox.vnpaytest.vn/paymentv2/vpcpay.html";
    static final String LINK_HASH = "e240a4f8f9a5d2f03249a31f3b43656fce3ac8e5d620ade230d75743cdf31945"
            + "212bc777479196561f8683112787becfdd5307311582944c6206b216652f3bcc";
    static final String IPN_HASH = "7b5d08ed90f7dd778cb2ec7da41e654a0492024d0b31472a40452ecd1c4b5cfb"
            + "cb18053414087d9a65d55f91dd7f84ba17f7ea0b5bbc992c18463542628616a2";

    static VnPaySigner signer(String secret) {
        return new VnPaySigner(new VnPayProperties("TESTCODE", secret, PAY_URL), "http://localhost:8080");
    }

    /** Tham số IPN mẫu (chưa có vnp_SecureHash). */
    static Map<String, String> ipnParams() {
        Map<String, String> p = new HashMap<>();
        p.put("vnp_Amount", "480000000");
        p.put("vnp_BankCode", "NCB");
        p.put("vnp_CardType", "ATM");
        p.put("vnp_OrderInfo", "Thanh toan don RW000123");
        p.put("vnp_PayDate", "20261217200530");
        p.put("vnp_ResponseCode", "00");
        p.put("vnp_TmnCode", "TESTCODE");
        p.put("vnp_TransactionNo", "14712345");
        p.put("vnp_TransactionStatus", "00");
        p.put("vnp_TxnRef", "1797512400000");
        return p;
    }

    @Test
    void linkSample_hashMatches() {
        Map<String, String> p = new TreeMap<>();
        p.put("vnp_Amount", "480000000");
        p.put("vnp_Command", "pay");
        p.put("vnp_CreateDate", "20261217200000");
        p.put("vnp_CurrCode", "VND");
        p.put("vnp_ExpireDate", "20261217201500");
        p.put("vnp_IpAddr", "127.0.0.1");
        p.put("vnp_Locale", "vn");
        p.put("vnp_OrderInfo", "Thanh toan don RW000123");
        p.put("vnp_OrderType", "other");
        p.put("vnp_ReturnUrl", "http://localhost:8080/api/payments/vnpay/return");
        p.put("vnp_TmnCode", "TESTCODE");
        p.put("vnp_TxnRef", "1797512400000");
        p.put("vnp_Version", "2.1.0");

        assertThat(signer(SECRET).hmac(VnPaySigner.query(p))).isEqualTo(LINK_HASH);
    }

    @Test
    void checkoutUrl_fromPaymentRow_isSampleLink() {
        Payment p = new Payment();
        p.setAmount(4_800_000L);
        p.setProviderOrderCode(1797512400000L);
        p.setDescription("RW000123");
        p.setCreatedAt(Instant.parse("2026-12-17T13:00:00Z")); // 20:00 giờ VN
        p.setExpiresAt(Instant.parse("2026-12-17T13:15:00Z"));

        assertThat(signer(SECRET).checkoutUrl(p, "127.0.0.1")).isEqualTo(PAY_URL
                + "?vnp_Amount=480000000&vnp_Command=pay&vnp_CreateDate=20261217200000&vnp_CurrCode=VND"
                + "&vnp_ExpireDate=20261217201500&vnp_IpAddr=127.0.0.1&vnp_Locale=vn"
                + "&vnp_OrderInfo=Thanh+toan+don+RW000123&vnp_OrderType=other"
                + "&vnp_ReturnUrl=http%3A%2F%2Flocalhost%3A8080%2Fapi%2Fpayments%2Fvnpay%2Freturn"
                + "&vnp_TmnCode=TESTCODE&vnp_TxnRef=1797512400000&vnp_Version=2.1.0"
                + "&vnp_SecureHash=" + LINK_HASH);
    }

    @Test
    void ipnSample_verifies_evenUppercaseOrWithHashType() {
        Map<String, String> p = ipnParams();
        p.put("vnp_SecureHash", IPN_HASH);
        assertThat(signer(SECRET).verify(p)).isTrue();

        p.put("vnp_SecureHash", IPN_HASH.toUpperCase());
        p.put("vnp_SecureHashType", "HmacSHA512");
        p.put("other", "bỏ qua tham số không phải vnp_");
        assertThat(signer(SECRET).verify(p)).isTrue();
    }

    @Test
    void tamperedOrMissingHashOrNotConfigured_fails() {
        Map<String, String> p = ipnParams();
        p.put("vnp_SecureHash", IPN_HASH);
        assertThat(signer("WRONGSECRET").verify(p)).isFalse();
        assertThat(signer("").verify(p)).isFalse();

        p.put("vnp_Amount", "480000100");
        assertThat(signer(SECRET).verify(p)).isFalse();

        p.remove("vnp_SecureHash");
        assertThat(signer(SECRET).verify(p)).isFalse();
    }

    @Test
    void clientIp_firstForwardedFor_elseRemote_ipv6LoopbackIsLocal() {
        assertThat(VnPaySigner.clientIp("203.0.113.7, 10.0.0.1", "10.0.0.2")).isEqualTo("203.0.113.7");
        assertThat(VnPaySigner.clientIp(null, "192.168.1.5")).isEqualTo("192.168.1.5");
        assertThat(VnPaySigner.clientIp("", "0:0:0:0:0:0:0:1")).isEqualTo("127.0.0.1");
        assertThat(VnPaySigner.clientIp("::1", "10.0.0.2")).isEqualTo("127.0.0.1");
    }
}
