package com.rentwear.rental.extension.dto;

import com.rentwear.payment.dto.PaymentDto;

/** Khách vừa tạo yêu cầu gia hạn: chuyển thẳng tới payment.checkoutUrl (contract Iter4 5.6). */
public record ExtensionCreated(ExtensionDto extension, PaymentDto payment) {
}
