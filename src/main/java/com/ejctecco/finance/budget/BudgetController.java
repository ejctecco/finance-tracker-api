package com.ejctecco.finance.budget;

import com.ejctecco.finance.budget.dto.BudgetRequest;
import com.ejctecco.finance.budget.dto.BudgetResponse;
import com.ejctecco.finance.budget.dto.BudgetUpdateRequest;
import com.ejctecco.finance.common.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/budgets")
public class BudgetController {

    private final BudgetService service;
    private final BudgetMapper mapper;

    public BudgetController(BudgetService service, BudgetMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BudgetResponse create(@Valid @RequestBody BudgetRequest request) {
        return mapper.toResponse(service.create(CurrentUser.userId(), request.categoryId(),
                request.month(), request.amount()));
    }

    @GetMapping
    public List<BudgetResponse> list(@RequestParam String month) {
        return service.list(CurrentUser.userId(), month).stream().map(mapper::toResponse).toList();
    }

    @PutMapping("/{id}")
    public BudgetResponse update(@PathVariable Long id, @Valid @RequestBody BudgetUpdateRequest request) {
        return mapper.toResponse(service.update(id, CurrentUser.userId(), request.amount()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id, CurrentUser.userId());
    }
}
