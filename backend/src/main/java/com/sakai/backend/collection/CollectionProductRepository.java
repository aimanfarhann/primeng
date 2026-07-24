package com.sakai.backend.collection;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CollectionProductRepository extends JpaRepository<CollectionProduct, UUID> {

    List<CollectionProduct> findByCollectionIdOrderByPositionAsc(UUID collectionId);

    void deleteByCollectionId(UUID collectionId);
}
