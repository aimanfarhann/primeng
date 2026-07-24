package com.sakai.backend.admin;

import com.sakai.backend.inventory.InventoryAdminService;
import com.sakai.backend.inventory.InventoryAdminService.InventoryRow;
import com.sakai.backend.inventory.InventoryAdminService.LowStockRow;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/inventory")
@PreAuthorize("hasRole('ADMIN')")
public class AdminInventoryController {

    public record AdjustRequest(@NotNull Integer delta, String note) {
    }

    private final InventoryAdminService inventoryAdminService;

    public AdminInventoryController(InventoryAdminService inventoryAdminService) {
        this.inventoryAdminService = inventoryAdminService;
    }

    @GetMapping
    public Page<InventoryRow> list(Pageable pageable) {
        return inventoryAdminService.list(pageable);
    }

    @GetMapping("/low-stock")
    public List<LowStockRow> lowStock() {
        return inventoryAdminService.lowStock();
    }

    @PostMapping("/{variantId}/adjust")
    public InventoryRow adjust(@PathVariable UUID variantId, @RequestBody AdjustRequest request, Authentication auth) {
        return inventoryAdminService.adjust(variantId, request.delta(), request.note(), auth.getName());
    }
}
