package com.ejctecco.finance.category;

import com.ejctecco.finance.common.error.ConflictException;
import com.ejctecco.finance.common.error.NotFoundException;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {

    private final CategoryRepository repository;

    public CategoryService(CategoryRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public Category create(Long userId, String name, CategoryType type) {
        String clean = name.trim();
        if (repository.existsDuplicate(userId, type, clean, null)) {
            throw duplicate(clean, type);
        }
        try {
            return repository.saveAndFlush(new Category(userId, clean, type));
        } catch (DataIntegrityViolationException e) {
            throw duplicate(clean, type);
        }
    }

    @Transactional(readOnly = true)
    public List<Category> list(Long userId, CategoryType type) {
        return type == null
                ? repository.findAllByUserIdOrderByNameAscIdAsc(userId)
                : repository.findAllByUserIdAndTypeOrderByNameAscIdAsc(userId, type);
    }

    /** Returns the category if it belongs to the user; otherwise throws NotFoundException (404). */
    @Transactional(readOnly = true)
    public Category getOwned(Long id, Long userId) {
        return repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("Category not found"));
    }

    @Transactional
    public Category rename(Long id, Long userId, String name) {
        Category category = getOwned(id, userId);
        String clean = name.trim();
        if (repository.existsDuplicate(userId, category.getType(), clean, id)) {
            throw duplicate(clean, category.getType());
        }
        category.setName(clean);
        try {
            return repository.saveAndFlush(category);
        } catch (DataIntegrityViolationException e) {
            throw duplicate(clean, category.getType());
        }
    }

    @Transactional
    public void delete(Long id, Long userId) {
        Category category = getOwned(id, userId);
        try {
            repository.delete(category);
            repository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Category is in use by transactions or budgets", e);
        }
    }

    private static ConflictException duplicate(String name, CategoryType type) {
        return new ConflictException("A " + type + " category named '" + name + "' already exists");
    }
}
