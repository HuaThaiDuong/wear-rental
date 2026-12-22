package com.rentwear.policy.admin;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.common.ApiException;
import com.rentwear.policy.PolicyChange;
import com.rentwear.policy.PolicyChangeRepository;
import com.rentwear.policy.RentalPolicy;
import com.rentwear.policy.RentalPolicyRepository;
import com.rentwear.policy.admin.dto.PolicyChangeDto;
import com.rentwear.policy.admin.dto.SettingDto;
import com.rentwear.user.User;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;

/** Setting List (contract Iter3 3.10, 6.4). RentalPolicies đọc DB mỗi lần nên giá trị mới có hiệu lực ngay. */
@Service
@RequiredArgsConstructor
public class SettingsService {
    static final int MAX_HISTORY = 200;

    // Cặp (nhỏ, lớn) phải giữ nhỏ ≤ lớn
    private static final List<List<String>> PAIRS = List.of(
            List.of("MIN_RENTAL_DAYS", "MAX_RENTAL_DAYS"),
            List.of("MIN_LEAD_DAYS", "BOOKING_WINDOW_DAYS"));

    private final RentalPolicyRepository policies;
    private final PolicyChangeRepository changes;
    private final EntityManager em;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<SettingDto> list() {
        return policies.findAllByOrderBySortOrderAsc().stream().map(SettingDto::from).toList();
    }

    @Transactional
    public SettingDto update(String code, long value, Long actorId) {
        List<String> pair = PAIRS.stream().filter(p -> p.contains(code)).findFirst().orElse(List.of(code));
        // Khóa cả cặp theo thứ tự tên: hai admin sửa MIN và MAX cùng lúc không thể cùng qua kiểm tra chéo
        Map<String, RentalPolicy> locked = pair.stream().sorted()
                .map(c -> em.find(RentalPolicy.class, c, LockModeType.PESSIMISTIC_WRITE))
                .filter(p -> p != null)
                .collect(Collectors.toMap(RentalPolicy::getCode, p -> p));
        RentalPolicy policy = locked.get(code);
        if (policy == null) {
            throw ApiException.notFound("Không tìm thấy cài đặt");
        }
        long min = policy.getMinValue() == null ? 0 : policy.getMinValue();
        long max = policy.getMaxValue() == null ? Integer.MAX_VALUE : policy.getMaxValue();
        if (value < min || value > max) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "POLICY_OUT_OF_RANGE",
                    "Giá trị từ " + min + " đến " + max);
        }
        if (policy.getValue() == value) {
            return SettingDto.from(policy);
        }
        if (pair.size() == 2) {
            RentalPolicy low = locked.get(pair.get(0)), high = locked.get(pair.get(1));
            long lowValue = low == policy ? value : low.getValue();
            long highValue = high == policy ? value : high.getValue();
            if (lowValue > highValue) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "POLICY_CONFLICT",
                        low.getName() + " không được lớn hơn " + high.getName());
            }
        }
        Instant now = clock.instant();
        User actor = em.getReference(User.class, actorId);
        PolicyChange change = new PolicyChange();
        change.setCode(code);
        change.setOldValue(policy.getValue());
        change.setNewValue(value);
        change.setChangedBy(actor);
        change.setChangedAt(now);
        changes.save(change);
        policy.setValue(value);
        policy.setUpdatedAt(now);
        policy.setUpdatedBy(actor);
        return SettingDto.from(policy);
    }

    @Transactional(readOnly = true)
    public List<PolicyChangeDto> history(String code, int limit) {
        if (limit < 1 || limit > MAX_HISTORY) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_HISTORY);
        }
        Map<String, String> names = policies.findAll().stream()
                .collect(Collectors.toMap(RentalPolicy::getCode, RentalPolicy::getName));
        boolean byCode = code != null && !code.isBlank();
        if (byCode && !names.containsKey(code)) {
            throw ApiException.notFound("Không tìm thấy cài đặt");
        }
        var query = em.createQuery("select c from PolicyChange c left join fetch c.changedBy"
                + (byCode ? " where c.code = :code" : "") + " order by c.changedAt desc, c.id desc",
                PolicyChange.class).setMaxResults(limit);
        if (byCode) {
            query.setParameter("code", code);
        }
        return query.getResultList().stream()
                .map(c -> new PolicyChangeDto(c.getCode(), names.get(c.getCode()), c.getOldValue(),
                        c.getNewValue(), c.getChangedBy() == null ? null : c.getChangedBy().getFullName(),
                        c.getChangedAt()))
                .toList();
    }
}
