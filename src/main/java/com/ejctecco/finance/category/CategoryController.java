package com.ejctecco.finance.category;

import com.ejctecco.finance.category.dto.CategoryRequest;
import com.ejctecco.finance.category.dto.CategoryResponse;
import com.ejctecco.finance.category.dto.CategoryUpdateRequest;
import com.ejctecco.finance.common.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/categories")
public class CategoryController {

    private final CategoryService service;
    private final CategoryMapper mapper;

    public CategoryController(CategoryService service, CategoryMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryResponse create(@Valid @RequestBody CategoryRequest request) {
        return mapper.toResponse(service.create(CurrentUser.userId(), request.name(), request.type()));
    }

    @GetMapping
    public List<CategoryResponse> list(@RequestParam(required = false) CategoryType type) {
        return service.list(CurrentUser.userId(), type).stream().map(mapper::toResponse).toList();
    }

    @GetMapping("/{id}")
    public CategoryResponse get(@PathVariable Long id) {
        return mapper.toResponse(service.getOwned(id, CurrentUser.userId()));
    }

    @PutMapping("/{id}")
    public CategoryResponse rename(@PathVariable Long id, @Valid @RequestBody CategoryUpdateRequest request) {
        return mapper.toResponse(service.rename(id, CurrentUser.userId(), request.name()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id, CurrentUser.userId());
    }
}
