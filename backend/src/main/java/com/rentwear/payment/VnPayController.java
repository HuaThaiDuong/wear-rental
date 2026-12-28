package com.rentwear.payment;

import java.net.URI;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.payment.PaymentService.VnPayResult;
import com.rentwear.payment.dto.VnPayIpnResponse;

/**
 * VNPay gọi IPN (8.4) và đưa khách về return (8.3). Public, chữ ký kiểm trong PaymentService.handleVnPay, hàm này
 * không ném lỗi nên IPN luôn 200 và return luôn 302.
 */
@RestController
@RequestMapping("/api/payments/vnpay")
public class VnPayController {
    private final PaymentService paymentService;
    private final String frontendUrl;

    public VnPayController(PaymentService paymentService, @Value("${app.frontend-url}") String frontendUrl) {
        this.paymentService = paymentService;
        this.frontendUrl = frontendUrl;
    }

    @GetMapping("/ipn")
    public VnPayIpnResponse ipn(@RequestParam Map<String, String> params) {
        VnPayResult r = paymentService.handleVnPay(params);
        return new VnPayIpnResponse(r.code(), r.message());
    }

    /**
     * Có đơn → trang kết quả (frontend gọi 8.2 để xem trạng thái); khoản gia hạn → trang chi tiết đơn (Iter4 5.6); sai chữ
     * ký/không thấy payment → đơn của tôi.
     */
    @GetMapping("/return")
    public ResponseEntity<Void> returnUrl(@RequestParam Map<String, String> params) {
        VnPayResult r = paymentService.handleVnPay(params);
        String path;
        if (r.orderId() == null) {
            path = "/account/rentals";
        } else if (r.extensionId() != null) {
            path = "/account/rentals/" + r.orderId() + "?extension=" + r.extensionId();
        } else {
            path = "/payment/" + r.orderId() + "/result";
        }
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(frontendUrl + path)).build();
    }
}
