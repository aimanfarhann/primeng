package com.sakai.backend.collection;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

/** Membership of a product in a collection, with a manual position. */
@Entity
@Table(name = "collection_products")
public class CollectionProduct extends BaseEntity {

    @Column(name = "collection_id", nullable = false)
    private UUID collectionId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(nullable = false)
    private int position;

    protected CollectionProduct() {
    }

    public CollectionProduct(UUID collectionId, UUID productId, int position) {
        this.collectionId = collectionId;
        this.productId = productId;
        this.position = position;
    }

    public UUID getCollectionId() {
        return collectionId;
    }

    public UUID getProductId() {
        return productId;
    }

    public int getPosition() {
        return position;
    }
}
