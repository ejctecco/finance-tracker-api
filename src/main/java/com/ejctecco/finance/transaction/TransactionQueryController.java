package com.ejctecco.finance.transaction;

import com.ejctecco.finance.common.security.CurrentUser;
import com.ejctecco.finance.common.web.PageParams;
import com.ejctecco.finance.common.web.PageResponse;
import com.ejctecco.finance.transaction.dto.TransactionResponse;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TransactionQueryController {

    private final TransactionQueryService service;
    private final TransactionMapper mapper;

    public TransactionQueryController(TransactionQueryService service, TransactionMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @GetMapping("/api/transactions")
    public PageResponse<TransactionResponse> list(
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        PageParams params = PageParams.of(page, size);
        return PageResponse.from(
                service.search(CurrentUser.userId(), accountId, categoryId, type, from, to, params),
                mapper::toResponse);
    }
}
