package com.ejctecco.finance.category.dto;

import com.ejctecco.finance.category.CategoryType;

public record CategoryResponse(Long id, String name, CategoryType type) {
}
