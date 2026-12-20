package com.ejctecco.finance.category;

import com.ejctecco.finance.auth.events.UserRegisteredEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Observer of UserRegisteredEvent. Synchronous: runs in the publisher's transaction. */
@Component
public class DefaultCategorySeeder {

    private final CategoryRepository repository;

    public DefaultCategorySeeder(CategoryRepository repository) {
        this.repository = repository;
    }

    @EventListener
    public void onUserRegistered(UserRegisteredEvent event) {
        repository.saveAll(DefaultCategories.forUser(event.userId()));
    }
}
