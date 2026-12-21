package com.ejctecco.finance.category;

import java.util.List;

/** Categories every new user starts with. */
public final class DefaultCategories {

    public static final List<String> EXPENSE =
            List.of("Food", "Transport", "Housing", "Utilities", "Leisure", "Health", "Other");
    public static final List<String> INCOME = List.of("Salary", "Other");

    private DefaultCategories() {
    }

    public static List<Category> forUser(Long userId) {
        return java.util.stream.Stream.concat(
                        EXPENSE.stream().map(n -> new Category(userId, n, CategoryType.EXPENSE)),
                        INCOME.stream().map(n -> new Category(userId, n, CategoryType.INCOME)))
                .toList();
    }
}
