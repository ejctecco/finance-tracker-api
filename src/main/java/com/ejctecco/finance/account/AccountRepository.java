package com.ejctecco.finance.account;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByIdAndUserId(Long id, Long userId);

    List<Account> findAllByUserIdOrderByName(Long userId);

    /** Locks the rows (SELECT ... FOR UPDATE) in id order to avoid deadlocks. Use inside a transaction. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Account> findAllByIdInAndUserIdOrderById(Collection<Long> ids, Long userId);
}
