package com.sakai.backend.returns;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

/** A line of a return request: an order item and the quantity being returned. */
@Entity
@Table(name = "return_request_items")
public class ReturnRequestItem extends BaseEntity {

    @Column(name = "return_request_id", nullable = false)
    private UUID returnRequestId;

    @Column(name = "order_item_id", nullable = false)
    private UUID orderItemId;

    @Column(nullable = false)
    private int quantity;

    protected ReturnRequestItem() {
    }

    public ReturnRequestItem(UUID returnRequestId, UUID orderItemId, int quantity) {
        this.returnRequestId = returnRequestId;
        this.orderItemId = orderItemId;
        this.quantity = quantity;
    }

    public UUID getReturnRequestId() {
        return returnRequestId;
    }

    public UUID getOrderItemId() {
        return orderItemId;
    }

    public int getQuantity() {
        return quantity;
    }
}
