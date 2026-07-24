package com.sakai.backend.promotion;

import com.sakai.backend.common.SlugUtil;
import com.sakai.backend.common.exception.ConflictException;
import com.sakai.backend.common.exception.NotFoundException;
import com.sakai.backend.promotion.dto.CouponDtos.CouponRequest;
import com.sakai.backend.promotion.dto.CouponDtos.CouponResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CouponAdminService {

    private final CouponRepository couponRepository;

    public CouponAdminService(CouponRepository couponRepository) {
        this.couponRepository = couponRepository;
    }

    @Transactional(readOnly = true)
    public List<CouponResponse> list() {
        return couponRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional
    public CouponResponse create(CouponRequest request) {
        String code = normalize(request.code());
        if (couponRepository.findByCode(code).isPresent()) {
            throw new ConflictException("A coupon with this code already exists");
        }
        Coupon coupon = new Coupon(code, CouponType.valueOf(request.type().toUpperCase()), request.value(),
                request.minSubtotal(), request.maxDiscount(), request.usageLimit(), request.perUserLimit());
        if (request.active() != null) {
            coupon.setActive(request.active());
        }
        return toResponse(couponRepository.save(coupon));
    }

    @Transactional
    public CouponResponse update(UUID id, CouponRequest request) {
        Coupon coupon = couponRepository.findById(id).orElseThrow(() -> new NotFoundException("Coupon not found"));
        coupon.setType(CouponType.valueOf(request.type().toUpperCase()));
        coupon.setValue(request.value());
        coupon.setMinSubtotal(request.minSubtotal());
        coupon.setMaxDiscount(request.maxDiscount());
        coupon.setUsageLimit(request.usageLimit());
        coupon.setPerUserLimit(request.perUserLimit());
        if (request.active() != null) {
            coupon.setActive(request.active());
        }
        return toResponse(couponRepository.save(coupon));
    }

    @Transactional
    public void delete(UUID id) {
        Coupon coupon = couponRepository.findById(id).orElseThrow(() -> new NotFoundException("Coupon not found"));
        couponRepository.delete(coupon);
    }

    private String normalize(String code) {
        return SlugUtil.toSlug(code).replace("-", "").toUpperCase();
    }

    private CouponResponse toResponse(Coupon c) {
        return new CouponResponse(c.getId(), c.getCode(), c.getType().name(), c.getValue(), c.getMinSubtotal(),
                c.getMaxDiscount(), c.getUsageLimit(), c.getUsageCount(), c.getPerUserLimit(), c.isActive());
    }
}
