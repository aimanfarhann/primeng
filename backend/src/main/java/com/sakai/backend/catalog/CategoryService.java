package com.sakai.backend.catalog;

import com.sakai.backend.catalog.dto.CategoryDtos.CategoryRequest;
import com.sakai.backend.catalog.dto.CategoryDtos.CategoryResponse;
import com.sakai.backend.common.SlugUtil;
import com.sakai.backend.common.exception.ConflictException;
import com.sakai.backend.common.exception.NotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final CatalogMapper mapper;

    public CategoryService(CategoryRepository categoryRepository, CatalogMapper mapper) {
        this.categoryRepository = categoryRepository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listActive() {
        return mapper.toCategoryResponses(categoryRepository.findByActiveTrueOrderBySortOrderAscNameAsc());
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listAll() {
        return mapper.toCategoryResponses(categoryRepository.findAll());
    }

    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        String slug = resolveSlug(request.slug(), request.name());
        if (categoryRepository.existsBySlug(slug)) {
            throw new ConflictException("A category with this slug already exists");
        }
        Category category = new Category(request.name(), slug, request.parentId(), request.sortOrder());
        if (request.active() != null) {
            category.setActive(request.active());
        }
        return mapper.toResponse(categoryRepository.save(category));
    }

    @Transactional
    public CategoryResponse update(UUID id, CategoryRequest request) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Category not found"));
        category.setName(request.name());
        category.setParentId(request.parentId());
        category.setSortOrder(request.sortOrder());
        if (request.active() != null) {
            category.setActive(request.active());
        }
        if (request.slug() != null && !request.slug().isBlank()) {
            String slug = SlugUtil.toSlug(request.slug());
            if (!slug.equals(category.getSlug()) && categoryRepository.existsBySlug(slug)) {
                throw new ConflictException("A category with this slug already exists");
            }
            category.setSlug(slug);
        }
        return mapper.toResponse(categoryRepository.save(category));
    }

    @Transactional
    public void delete(UUID id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Category not found"));
        categoryRepository.delete(category);
    }

    private String resolveSlug(String requestedSlug, String name) {
        String base = (requestedSlug != null && !requestedSlug.isBlank())
                ? SlugUtil.toSlug(requestedSlug)
                : SlugUtil.toSlug(name);
        String slug = base;
        int suffix = 2;
        while (categoryRepository.existsBySlug(slug)) {
            slug = base + "-" + suffix++;
        }
        return slug;
    }
}
