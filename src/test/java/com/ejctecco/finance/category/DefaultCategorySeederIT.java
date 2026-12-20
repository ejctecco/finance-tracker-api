package com.ejctecco.finance.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ejctecco.finance.auth.events.UserRegisteredEvent;
import com.ejctecco.finance.support.AbstractIntegrationTest;
import com.ejctecco.finance.support.TestUsers.TestUser;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

class DefaultCategorySeederIT extends AbstractIntegrationTest {

    @Autowired
    ApplicationEventPublisher publisher;
    @Autowired
    TransactionTemplate tx;

    @Test
    void seedsSevenExpenseAndTwoIncomeCategories() {
        TestUser user = users.create();

        tx.executeWithoutResult(s -> publisher.publishEvent(new UserRegisteredEvent(user.id())));

        List<String> expense = names(user.id(), "EXPENSE");
        List<String> income = names(user.id(), "INCOME");
        assertThat(expense).containsExactlyInAnyOrderElementsOf(DefaultCategories.EXPENSE).hasSize(7);
        assertThat(income).containsExactlyInAnyOrderElementsOf(DefaultCategories.INCOME).hasSize(2);
    }

    @Test
    void seedingRollsBackWithPublisherTransaction() {
        TestUser user = users.create();

        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            publisher.publishEvent(new UserRegisteredEvent(user.id()));
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(data.count("categories")).isZero();
    }

    private List<String> names(long userId, String type) {
        return jdbc.sql("SELECT name FROM categories WHERE user_id = :u AND type = :t")
                .param("u", userId).param("t", type).query(String.class).list();
    }
}
