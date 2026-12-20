package com.ejctecco.finance.category;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class DefaultCategoriesTest {

    @Test
    void definesExpectedNames() {
        assertThat(DefaultCategories.EXPENSE)
                .containsExactly("Food", "Transport", "Housing", "Utilities", "Leisure", "Health", "Other");
        assertThat(DefaultCategories.INCOME).containsExactly("Salary", "Other");
    }

    @Test
    void buildsNineCategoriesForUser() {
        List<Category> list = DefaultCategories.forUser(5L);

        assertThat(list).hasSize(9).allMatch(c -> c.getUserId().equals(5L));
        assertThat(list.stream().filter(c -> c.getType() == CategoryType.EXPENSE)).hasSize(7);
        assertThat(list.stream().filter(c -> c.getType() == CategoryType.INCOME)).hasSize(2);
    }
}
