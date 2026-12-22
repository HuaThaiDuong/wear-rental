package com.rentwear.rental.staff;

import java.time.LocalDate;
import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.common.PageResponse;
import com.rentwear.rental.ops.PickupService;
import com.rentwear.rental.ops.ReturnService;
import com.rentwear.rental.ops.SwapService;
import com.rentwear.rental.ops.dto.PickupRequest;
import com.rentwear.rental.ops.dto.ReturnPreviewDto;
import com.rentwear.rental.ops.dto.ReturnRequest;
import com.rentwear.rental.ops.dto.SwapOption;
import com.rentwear.rental.ops.dto.SwapRequest;
import com.rentwear.rental.staff.dto.ConfirmPaymentRequest;
import com.rentwear.rental.staff.dto.StaffCancelRequest;
import com.rentwear.rental.staff.dto.StaffOrderDetail;
import com.rentwear.rental.staff.dto.StaffOrderRow;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Đơn thuê cho nhân viên (contract 9; giao, đổi bộ, trả đồ: contract Iter3 5.1–5.3). Quyền STAFF, ADMIN do luật /api/staff/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/staff/orders")
@RequiredArgsConstructor
public class StaffOrderController {
    private final StaffOrderService service;
    private final PickupService pickupService;
    private final SwapService swapService;
    private final ReturnService returnService;

    @GetMapping
    public PageResponse<StaffOrderRow> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return service.list(q, status, from, to, sort, page, limit);
    }

    @GetMapping("/{id}")
    public StaffOrderDetail get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping("/{id}/confirm-payment")
    public StaffOrderDetail confirmPayment(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody ConfirmPaymentRequest req) {
        return service.confirmPayment(id, Long.valueOf(jwt.getSubject()), req);
    }

    @PostMapping("/{id}/cancel")
    public StaffOrderDetail cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody StaffCancelRequest req) {
        return service.cancel(id, Long.valueOf(jwt.getSubject()), req.reason());
    }

    @PostMapping("/{id}/pickup")
    public StaffOrderDetail pickup(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody PickupRequest req) {
        return pickupService.pickup(id, Long.valueOf(jwt.getSubject()), req);
    }

    @GetMapping("/{id}/items/{lineId}/swap-options")
    public List<SwapOption> swapOptions(@PathVariable Long id, @PathVariable Long lineId) {
        return swapService.options(id, lineId);
    }

    @PostMapping("/{id}/items/{lineId}/swap")
    public StaffOrderDetail swap(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable Long lineId,
            @RequestBody(required = false) SwapRequest req) {
        return swapService.swap(id, lineId, Long.valueOf(jwt.getSubject()), req == null ? null : req.itemId());
    }

    @PostMapping("/{id}/return/preview")
    public ReturnPreviewDto previewReturn(@PathVariable Long id, @Valid @RequestBody ReturnRequest req) {
        return returnService.preview(id, req);
    }

    @PostMapping("/{id}/return")
    public StaffOrderDetail returnItems(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody ReturnRequest req) {
        return returnService.returnItems(id, Long.valueOf(jwt.getSubject()), req);
    }
}
