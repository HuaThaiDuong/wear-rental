package com.rentwear.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.rentwear.common.GlobalExceptionHandler;
import com.rentwear.rental.RentalOrderStatus;

/**
 * IPN (8.4) và return (8.3) qua HTTP, với PaymentService và OrderService thật (repository giả, dựng như
 * PaymentServiceTest). Tham số là IPN mẫu ở contract 8.5, đổi vài giá trị rồi ký lại bằng khóa giả.
 */
class VnPayControllerTest {
    private static final String FRONTEND = "http://localhost:5173";

    private final PaymentServiceTest fx = new PaymentServiceTest();
    private final VnPaySigner signer = VnPaySignerTest.signer(VnPaySignerTest.SECRET);
    private MockMvc mockMvc;
    private Payment payment;

    @BeforeEach
    void setUp() {
        fx.setUp();
        payment = new Payment();
        payment.setId(9L);
        payment.setOrder(fx.order);
        payment.setMethod(PaymentMethod.VNPAY);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setAmount(4_800_000L);
        payment.setProviderOrderCode(PaymentServiceTest.TXN_REF);
        payment.setDescription("RW000123");
        given(fx.paymentRepository.findByProviderOrderCode(PaymentServiceTest.TXN_REF))
                .willReturn(Optional.of(payment));
        given(fx.paymentRepository.findById(9L)).willReturn(Optional.of(payment));
        mockMvc = MockMvcBuilders.standaloneSetup(new VnPayController(fx.service, FRONTEND))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    /** IPN mẫu + các cặp tên/giá trị đổi đi, đã ký. */
    private Map<String, String> signed(String... overrides) {
        Map<String, String> p = new TreeMap<>(VnPaySignerTest.ipnParams());
        for (int i = 0; i < overrides.length; i += 2) {
            p.put(overrides[i], overrides[i + 1]);
        }
        p.put("vnp_SecureHash", signer.hmac(VnPaySigner.query(p)));
        return p;
    }

    private ResultActions call(String endpoint, Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder req = get("/api/payments/vnpay/" + endpoint);
        params.forEach((k, v) -> req.param(k, v));
        return mockMvc.perform(req);
    }

    private void ipn(Map<String, String> params, String code, String message) throws Exception {
        call("ipn", params)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value(code))
                .andExpect(jsonPath("$.Message").value(message));
    }

    @Test
    void ipn_success_00_orderConfirmed() throws Exception {
        ipn(signed(), "00", "Confirm Success");

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(payment.getReference()).isEqualTo("14712345");
        assertThat(fx.order.getStatus()).isEqualTo(RentalOrderStatus.CONFIRMED);
        assertThat(fx.vest.getRentCount()).isEqualTo(9);
    }

    @Test
    void ipn_twice_confirmedOnce_then02() throws Exception {
        ipn(signed(), "00", "Confirm Success");
        ipn(signed(), "02", "Order already confirmed");

        verify(fx.paymentRepository, times(1)).save(any());
        assertThat(fx.vest.getRentCount()).isEqualTo(9);
    }

    @Test
    void ipn_badChecksum_97() throws Exception {
        Map<String, String> p = signed();
        p.put("vnp_Amount", "100"); // sửa sau khi ký

        ipn(p, "97", "Invalid Checksum");
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(fx.order.getStatus()).isEqualTo(RentalOrderStatus.PENDING_PAYMENT);
    }

    @Test
    void ipn_unknownTxnRef_01() throws Exception {
        ipn(signed("vnp_TxnRef", "999"), "01", "Order not found");
    }

    @Test
    void ipn_txnRefOfNonVnPayPayment_01() throws Exception {
        payment.setMethod(PaymentMethod.PAYOS);
        ipn(signed(), "01", "Order not found");
    }

    @Test
    void ipn_amountMismatch_04() throws Exception {
        ipn(signed("vnp_Amount", "480000050"), "04", "Invalid amount");
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void ipn_paymentAlreadyPaid_02() throws Exception {
        payment.setStatus(PaymentStatus.PAID);
        ipn(signed(), "02", "Order already confirmed");
        verify(fx.paymentRepository, never()).save(any());
    }

    @Test
    void ipn_customerCancelledOnVnPay_00_paymentCancelled_orderKept() throws Exception {
        ipn(signed("vnp_ResponseCode", "24", "vnp_TransactionStatus", "02"), "00", "Confirm Success");

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertThat(fx.order.getStatus()).isEqualTo(RentalOrderStatus.PENDING_PAYMENT);
        assertThat(fx.order.getItems()).allSatisfy(i -> assertThat(i.getActive()).isTrue());
    }

    @Test
    void ipn_responseOkButTransactionNotOk_notConfirmed() throws Exception {
        ipn(signed("vnp_TransactionStatus", "01"), "00", "Confirm Success");
        assertThat(fx.order.getStatus()).isEqualTo(RentalOrderStatus.PENDING_PAYMENT);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
    }

    @Test
    void ipn_unexpectedError_99_stillHttp200() throws Exception {
        given(fx.paymentRepository.findById(9L)).willThrow(new IllegalStateException("db down"));
        ipn(signed(), "99", "Unknown error");
    }

    @Test
    void ipn_orderAlreadyPaidAtStore_overpaid_refundPending() throws Exception {
        fx.order.setStatus(RentalOrderStatus.CONFIRMED);
        payment.setStatus(PaymentStatus.CANCELLED); // nhân viên xác nhận tiền mặt đã hủy link

        ipn(signed(), "00", "Confirm Success");

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(fx.paymentRepository, times(2)).save(saved.capture());
        Payment refund = saved.getAllValues().get(1);
        assertThat(refund.getType()).isEqualTo(PaymentType.REFUND);
        assertThat(refund.getMethod()).isEqualTo(PaymentMethod.BANK_TRANSFER);
        assertThat(refund.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(refund.getAmount()).isEqualTo(4_800_000L);
        assertThat(refund.getNote()).isEqualTo("Khách thanh toán VNPay khi đơn đã xác nhận");
        assertThat(fx.vest.getRentCount()).isEqualTo(7);
    }

    @Test
    void ipn_orderSwitchedToPayOnPickup_paidNotOverpaid_noRefund() throws Exception {
        fx.order.setStatus(RentalOrderStatus.CONFIRMED);
        fx.order.setPayOnPickup(true);
        payment.setStatus(PaymentStatus.CANCELLED); // hủy lúc khách chọn trả khi nhận đồ

        ipn(signed(), "00", "Confirm Success");

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(fx.order.getPaidAt()).isNotNull();
        verify(fx.paymentRepository).save(payment); // chỉ dòng VNPay, không có REFUND
    }

    @Test
    void return_valid_302ToResult_orderConfirmed() throws Exception {
        call("return", signed())
                .andExpect(status().isFound())
                .andExpect(redirectedUrl(FRONTEND + "/payment/123/result"));
        assertThat(fx.order.getStatus()).isEqualTo(RentalOrderStatus.CONFIRMED);

        // IPN tới sau return: không xác nhận lần 2
        ipn(signed(), "02", "Order already confirmed");
    }

    @Test
    void return_customerCancelled_302ToResult_paymentCancelled() throws Exception {
        call("return", signed("vnp_ResponseCode", "24", "vnp_TransactionStatus", "02"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl(FRONTEND + "/payment/123/result"));
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertThat(fx.order.getStatus()).isEqualTo(RentalOrderStatus.PENDING_PAYMENT);
    }

    @Test
    void return_badSignatureOrUnknownPayment_302ToRentals() throws Exception {
        Map<String, String> p = signed();
        p.put("vnp_ResponseCode", "00");
        p.put("vnp_SecureHash", "deadbeef");
        call("return", p)
                .andExpect(status().isFound())
                .andExpect(redirectedUrl(FRONTEND + "/account/rentals"));
        call("return", signed("vnp_TxnRef", "999"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl(FRONTEND + "/account/rentals"));
        assertThat(fx.order.getStatus()).isEqualTo(RentalOrderStatus.PENDING_PAYMENT);
    }

    @Test
    void return_unexpectedError_still302() throws Exception {
        given(fx.paymentRepository.findById(9L)).willThrow(new IllegalStateException("db down"));
        call("return", signed())
                .andExpect(status().isFound())
                .andExpect(redirectedUrl(FRONTEND + "/payment/123/result"));
    }
}
