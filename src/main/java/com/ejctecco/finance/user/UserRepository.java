package com.ejctecco.finance.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    /** Emails are stored trimmed and lowercase; callers must normalize before querying. */
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
