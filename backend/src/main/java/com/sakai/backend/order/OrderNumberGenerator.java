package com.sakai.backend.order;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Component;

/**
 * Human-readable order numbers: {@code ORD-YYYYMMDD-NNNN}, sequential per day.
 */
@Component
public class OrderNumberGenerator {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final ZoneId KL = ZoneId.of("Asia/Kuala_Lumpur");

    private final OrderRepository orderRepository;

    public OrderNumberGenerator(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    public String next() {
        String prefix = "ORD-" + LocalDate.now(KL).format(DAY) + "-";
        long todayCount = orderRepository.countByOrderNumberStartingWith(prefix);
        return prefix + String.format("%04d", todayCount + 1);
    }
}
