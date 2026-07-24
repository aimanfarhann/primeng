package com.sakai.backend.returns.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ReturnDtos {

    private ReturnDtos() {
    }

    public record ReturnLineInput(@NotNull UUID orderItemId, @Min(1) int quantity) {
    }

    public record CreateReturnRequest(
            @NotBlank String reason,
            String customerNote,
            @NotEmpty @Valid List<ReturnLineInput> items) {
    }

    public record TransitionInput(String note) {
    }

    public record ReturnItemLine(UUID orderItemId, String productName, String sku, int quantity, BigDecimal unitPrice) {
    }

    public record StatusEntry(String fromStatus, String toStatus, String changedBy, String note, Instant at) {
    }

    public record ReturnResponse(
            UUID id,
            String orderNumber,
            String status,
            String reason,
            String customerNote,
            String adminNote,
            BigDecimal refundAmount,
            Instant requestedAt,
            List<ReturnItemLine> items,
            List<StatusEntry> history,
            List<String> allowedTransitions) {
    }

    public record AdminReturnSummary(
            UUID id,
            String orderNumber,
            String customerEmail,
            String status,
            String reason,
            Instant requestedAt) {
    }
}
