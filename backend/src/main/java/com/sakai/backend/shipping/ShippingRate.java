package com.sakai.backend.shipping;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "shipping_rates")
public class ShippingRate extends BaseEntity {

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Region region;

    @Column(name = "min_weight_grams", nullable = false)
    private int minWeightGrams;

    @Column(name = "max_weight_grams", nullable = false)
    private int maxWeightGrams;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal price;

    @Column(name = "estimated_days", nullable = false)
    private int estimatedDays;

    protected ShippingRate() {
    }

    public String getName() {
        return name;
    }

    public Region getRegion() {
        return region;
    }

    public int getMinWeightGrams() {
        return minWeightGrams;
    }

    public int getMaxWeightGrams() {
        return maxWeightGrams;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public int getEstimatedDays() {
        return estimatedDays;
    }
}
