package com.sakai.backend.collection;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CollectionRepository extends JpaRepository<Collection, UUID> {

    Optional<Collection> findBySlug(String slug);

    boolean existsBySlug(String slug);

    List<Collection> findByActiveTrueOrderBySortOrderAscCreatedAtAsc();

    List<Collection> findAllByOrderBySortOrderAscCreatedAtAsc();
}
