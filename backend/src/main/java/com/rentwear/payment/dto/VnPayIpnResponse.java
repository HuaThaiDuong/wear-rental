package com.rentwear.payment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Body trả VNPay khi gọi IPN (contract 8.4), vd { "RspCode": "00", "Message": "Confirm Success" }. */
public record VnPayIpnResponse(
        @JsonProperty("RspCode") String rspCode,
        @JsonProperty("Message") String message) {
}
