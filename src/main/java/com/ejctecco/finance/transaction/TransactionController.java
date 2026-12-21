package com.ejctecco.finance.transaction;

import com.ejctecco.finance.common.security.CurrentUser;
import com.ejctecco.finance.transaction.dto.CreateTransactionRequest;
import com.ejctecco.finance.transaction.dto.CreateTransferRequest;
import com.ejctecco.finance.transaction.dto.TransactionResponse;
import com.ejctecco.finance.transaction.dto.UpdateTransactionRequest;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TransactionController {

    private final TransactionService service;
    private final TransactionMapper mapper;

    public TransactionController(TransactionService service, TransactionMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @PostMapping("/api/transactions")
    public ResponseEntity<TransactionResponse> create(@Valid @RequestBody CreateTransactionRequest request) {
        Transaction t = service.create(CurrentUser.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(t));
    }

    @PostMapping("/api/transfers")
    public ResponseEntity<TransactionResponse> transfer(@Valid @RequestBody CreateTransferRequest request) {
        Transaction t = service.transfer(CurrentUser.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(t));
    }

    @GetMapping("/api/transactions/{id}")
    public TransactionResponse get(@PathVariable Long id) {
        return mapper.toResponse(service.get(CurrentUser.userId(), id));
    }

    @PutMapping("/api/transactions/{id}")
    @ApiResponse(responseCode = "409", description = "The transaction was modified concurrently; retry")
    public TransactionResponse update(@PathVariable Long id, @Valid @RequestBody UpdateTransactionRequest request) {
        return mapper.toResponse(service.update(CurrentUser.userId(), id, request));
    }

    @DeleteMapping("/api/transactions/{id}")
    @ApiResponse(responseCode = "409", description = "The transaction was modified concurrently; retry")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(CurrentUser.userId(), id);
    }
}
