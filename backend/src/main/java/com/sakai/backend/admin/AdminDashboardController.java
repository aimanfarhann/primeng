package com.sakai.backend.admin;

import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductStatus;
import com.sakai.backend.inventory.InventoryItemRepository;
import com.sakai.backend.order.OrderRepository;
import com.sakai.backend.order.OrderStatus;
import com.sakai.backend.user.Role;
import com.sakai.backend.user.UserRepository;
import java.math.BigDecimal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/dashboard")
@PreAuthorize("hasRole('ADMIN')")
public class AdminDashboardController {

    public record DashboardMetrics(
            long totalOrders,
            long paidOrders,
            long pendingOrders,
            BigDecimal revenue,
            long customers,
            long activeProducts,
            long lowStockVariants) {
    }

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final InventoryItemRepository inventoryRepository;

    public AdminDashboardController(OrderRepository orderRepository, UserRepository userRepository,
                                    ProductRepository productRepository, InventoryItemRepository inventoryRepository) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
    }

    @GetMapping("/metrics")
    public DashboardMetrics metrics() {
        return new DashboardMetrics(
                orderRepository.count(),
                orderRepository.countByStatus(OrderStatus.PAID),
                orderRepository.countByStatus(OrderStatus.AWAITING_PAYMENT),
                orderRepository.sumGrandTotalByStatus(OrderStatus.PAID),
                userRepository.countByRole(Role.CUSTOMER),
                productRepository.countByStatus(ProductStatus.ACTIVE),
                inventoryRepository.countLowStock());
    }
}
