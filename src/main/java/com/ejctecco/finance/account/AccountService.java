package com.ejctecco.finance.account;

import com.ejctecco.finance.common.error.BusinessRuleException;
import com.ejctecco.finance.common.error.ConflictException;
import com.ejctecco.finance.common.error.NotFoundException;
import com.ejctecco.finance.account.dto.CreateAccountRequest;
import com.ejctecco.finance.account.dto.UpdateAccountRequest;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository repository;

    public AccountService(AccountRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public Account create(Long userId, CreateAccountRequest request) {
        BigDecimal initial = request.initialBalance() == null ? BigDecimal.ZERO : request.initialBalance();
        if (initial.signum() < 0 && request.type() != AccountType.CREDIT_CARD) {
            throw new BusinessRuleException("Initial balance can only be negative for CREDIT_CARD accounts");
        }
        Account account = new Account(userId, request.name().trim(), request.type(), initial);
        try {
            return repository.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("An account with that name already exists", e);
        }
    }

    @Transactional(readOnly = true)
    public List<Account> list(Long userId) {
        return repository.findAllByUserIdOrderByName(userId);
    }

    @Transactional(readOnly = true)
    public Account get(Long userId, Long id) {
        return repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("Account not found"));
    }

    @Transactional
    public Account rename(Long userId, Long id, UpdateAccountRequest request) {
        Account account = get(userId, id);
        account.setName(request.name().trim());
        try {
            return repository.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("An account with that name already exists", e);
        }
    }

    @Transactional
    public void delete(Long userId, Long id) {
        Account account = get(userId, id);
        try {
            repository.delete(account);
            repository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Account has transactions and cannot be deleted", e);
        }
    }
}
