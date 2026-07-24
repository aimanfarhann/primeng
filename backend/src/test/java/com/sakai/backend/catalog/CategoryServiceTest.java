package com.sakai.backend.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.sakai.backend.catalog.dto.CategoryDtos.CategoryRequest;
import com.sakai.backend.catalog.dto.CategoryDtos.CategoryResponse;
import com.sakai.backend.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Covers category management: create with an auto-generated slug, a two-level
 * parent/child hierarchy, listing, update, and delete.
 */
class CategoryServiceTest extends AbstractIntegrationTest {

    @Autowired
    private CategoryService categoryService;

    @Test
    void createNestedListUpdateDelete() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String rootName = "Electronics " + suffix;

        CategoryResponse root = categoryService.create(new CategoryRequest(rootName, null, null, 0, true));
        assertThat(root.id()).isNotNull();
        assertThat(root.slug()).isNotBlank();

        CategoryResponse child = categoryService.create(
                new CategoryRequest("Phones " + suffix, null, root.id(), 1, true));
        assertThat(child.parentId()).isEqualTo(root.id());

        assertThat(categoryService.listAll()).anyMatch(c -> c.id().equals(root.id()));
        assertThat(categoryService.listActive()).anyMatch(c -> c.id().equals(child.id()));

        CategoryResponse renamed = categoryService.update(root.id(),
                new CategoryRequest("Gadgets " + suffix, root.slug(), null, 0, true));
        assertThat(renamed.name()).isEqualTo("Gadgets " + suffix);

        categoryService.delete(child.id());
        assertThat(categoryService.listAll()).noneMatch(c -> c.id().equals(child.id()));
    }
}
