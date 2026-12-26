package com.rentwear.voucher;

import static java.util.stream.Collectors.toMap;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.cart.CartItem;
import com.rentwear.rental.cart.CartItemRepository;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.order.OrderService;
import com.rentwear.voucher.VoucherRedemptionRepository.Usage;
import com.rentwear.voucher.dto.VoucherCheckRequest;
import com.rentwear.voucher.dto.VoucherOption;
import com.rentwear.voucher.dto.VoucherQuote;

import lombok.RequiredArgsConstructor;

/**
 * Mã giảm giá phía khách (contract Iter4 3.5, 5.5). Gợi ý, xem trước và checkout dùng chung evaluate.
 * options, check không có @Transactional: expireOverdue() phải commit trước, không thì đơn đã hết giờ vẫn chiếm lượt.
 */
@Service
@RequiredArgsConstructor
public class VoucherService {
    /** Đơn luôn còn ít nhất số này để thanh toán online được. */
    static final long MIN_TOTAL = 10_000;
    private static final int MAX_ITEMS = 20;
    private static final DateTimeFormatter VN_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final VoucherRepository voucherRepository;
    private final VoucherRedemptionRepository redemptionRepository;
    private final CartItemRepository cartItemRepository;
    private final OrderExpiryService expiry;
    private final TransactionTemplate tx;
    private final Clock clock;

    /** Tiền thuê, tiền cọc trước khi giảm. */
    record Amounts(long rentalFee, long deposit) {
        static Amounts of(List<CartItem> lines) {
            long days = ChronoUnit.DAYS.between(lines.get(0).getStartDate(), lines.get(0).getEndDate()) + 1;
            return new Amounts(
                    lines.stream().mapToLong(l -> l.getProduct().getPricePerDay() * days * l.getQuantity()).sum(),
                    lines.stream().mapToLong(l -> l.getProduct().getDepositAmount() * l.getQuantity()).sum());
        }
    }

    /** reason null: dùng được, discount > 0. Có reason: discount = 0. */
    record Evaluation(long discount, String reason) {
    }

    /** Mã đã khóa và số tiền được giảm, để lưu lượt dùng sau khi có id đơn. */
    public record Applied(Voucher voucher, long discount) {
    }

    /** Mã công khai đang chạy; dùng được xếp trước, giảm nhiều trước. */
    public List<VoucherOption> options(Long userId, List<Long> cartItemIds) {
        List<Long> ids = cartItemIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty() || ids.size() > MAX_ITEMS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Chọn ít nhất 1 món để đặt");
        }
        expiry.expireOverdue();
        return tx.execute(s -> {
            Amounts amounts = amounts(userId, ids);
            LocalDate today = LocalDate.now(clock);
            List<Voucher> vouchers = voucherRepository.findSuggested(today);
            List<Long> voucherIds = vouchers.stream().map(Voucher::getId).toList();
            Map<Long, Long> used = counts(redemptionRepository.usages(voucherIds));
            Map<Long, Long> mine = counts(redemptionRepository.usagesOfUser(voucherIds, userId));
            return vouchers.stream().map(v -> {
                Evaluation e = evaluate(v, amounts, used.getOrDefault(v.getId(), 0L),
                        mine.getOrDefault(v.getId(), 0L), today);
                return new VoucherOption(v.getCode(), v.getName(), e.discount(), e.reason() == null, e.reason());
            }).sorted(Comparator.comparing(VoucherOption::applicable)
                    .thenComparing(VoucherOption::discountAmount).reversed()
                    .thenComparing(VoucherOption::code)).toList();
        });
    }

    /** Xem trước tiền khi áp mã. Không giữ lượt: checkout kiểm lại từ đầu. */
    public VoucherQuote check(Long userId, VoucherCheckRequest req) {
        expiry.expireOverdue();
        return tx.execute(s -> {
            Amounts a = amounts(userId, req.cartItemIds());
            Applied applied = require(voucherRepository.findByCode(req.code()), userId, a);
            return new VoucherQuote(applied.voucher().getCode(), applied.voucher().getName(), a.rentalFee(),
                    a.deposit(), applied.discount(), a.rentalFee() - applied.discount() + a.deposit());
        });
    }

    /**
     * Checkout: khóa mã rồi mới đếm lượt, hai khách giành lượt cuối thì khách sau chờ và thấy hết lượt.
     * Gọi trong transaction của checkout, trước khi chèn đơn. Gán mã và số giảm cho đơn; mã không dùng được thì ném lỗi.
     */
    public Applied apply(RentalOrder order, String code, List<CartItem> lines) {
        Applied applied = require(voucherRepository.findWithLockByCode(code), order.getUserId(), Amounts.of(lines));
        order.setVoucherCode(applied.voucher().getCode());
        order.setDiscountAmount(applied.discount());
        return applied;
    }

    /** Lưu lượt dùng, cùng transaction với apply, sau khi đơn có id. */
    public void redeem(Applied applied, RentalOrder order) {
        VoucherRedemption r = new VoucherRedemption();
        r.setVoucher(applied.voucher());
        r.setOrderId(order.getId());
        r.setUserId(order.getUserId());
        r.setDiscountAmount(applied.discount());
        r.setCreatedAt(Instant.now(clock));
        redemptionRepository.save(r);
    }

    /** Đơn chưa thu đồng nào bị hủy: trả lại lượt. Đơn hết hạn thì OrderExpiryService tự trả. */
    public void release(RentalOrder order, Instant now) {
        if (order.getVoucherCode() != null) {
            redemptionRepository.releaseByOrderIds(List.of(order.getId()), now);
        }
    }

    /** Đơn EXPIRED được bật lại vì tiền về trễ: lượt cũng bật lại, không xét giới hạn. */
    public void restore(RentalOrder order) {
        if (order.getVoucherCode() != null) {
            redemptionRepository.restoreByOrderId(order.getId());
        }
    }

    private Applied require(Optional<Voucher> found, Long userId, Amounts amounts) {
        Voucher v = found.filter(Voucher::isActive).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                "VOUCHER_NOT_FOUND", "Mã giảm giá không tồn tại"));
        List<Long> id = List.of(v.getId());
        Evaluation e = evaluate(v, amounts, counts(redemptionRepository.usages(id)).getOrDefault(v.getId(), 0L),
                counts(redemptionRepository.usagesOfUser(id, userId)).getOrDefault(v.getId(), 0L),
                LocalDate.now(clock));
        if (e.reason() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "VOUCHER_NOT_APPLICABLE", e.reason());
        }
        return new Applied(v, e.discount());
    }

    /** Kiểm điều kiện đúng thứ tự contract 3.5 và tính tiền giảm. Mã đang bật (người gọi đã xét). */
    static Evaluation evaluate(Voucher v, Amounts a, long used, long usedByUser, LocalDate today) {
        if (today.isBefore(v.getStartDate())) {
            return refuse("Mã dùng được từ " + v.getStartDate().format(VN_DATE));
        }
        if (today.isAfter(v.getEndDate())) {
            return refuse("Mã đã hết hạn");
        }
        if (a.rentalFee() < v.getMinRentalFee()) {
            return refuse("Mã áp dụng cho tiền thuê từ " + OrderEventService.vnd(v.getMinRentalFee()));
        }
        if (v.getUsageLimit() != null && used >= v.getUsageLimit()) {
            return refuse("Mã đã hết lượt dùng");
        }
        if (usedByUser >= v.getPerUserLimit()) {
            return refuse("Bạn đã dùng hết lượt của mã này");
        }
        long discount = v.getValue();
        if (v.getType() == VoucherType.PERCENT) {
            // Làm tròn xuống nghìn trước, chặn maxDiscount sau
            discount = a.rentalFee() * v.getValue() / 100 / 1000 * 1000;
            if (v.getMaxDiscount() != null) {
                discount = Math.min(discount, v.getMaxDiscount());
            }
        }
        discount = Math.min(discount, Math.min(a.rentalFee(), a.rentalFee() + a.deposit() - MIN_TOTAL));
        return discount > 0 ? new Evaluation(discount, null) : refuse("Mã không giảm được cho đơn này");
    }

    private static Evaluation refuse(String reason) {
        return new Evaluation(0, reason);
    }

    private Amounts amounts(Long userId, List<Long> cartItemIds) {
        List<CartItem> lines = cartItemRepository.findByIdInAndUserIdOrderByIdAsc(cartItemIds, userId);
        OrderService.requireCheckoutLines(lines, cartItemIds);
        return Amounts.of(lines);
    }

    private static Map<Long, Long> counts(Collection<Usage> usages) {
        return usages.stream().collect(toMap(Usage::voucherId, Usage::used));
    }
}
