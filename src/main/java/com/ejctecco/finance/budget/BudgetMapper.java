package com.ejctecco.finance.budget;

import com.ejctecco.finance.budget.dto.BudgetResponse;
import org.springframework.stereotype.Component;

@Component
public class BudgetMapper {

    public BudgetResponse toResponse(BudgetView view) {
        Budget b = view.budget();
        return new BudgetResponse(
                b.getId(),
                b.getCategoryId(),
                view.categoryName(),
                BudgetMonth.format(b.getBudgetMonth()),
                b.getAmount(),
                view.spent(),
                BudgetCalculator.remaining(b.getAmount(), view.spent()),
                BudgetCalculator.percentUsed(b.getAmount(), view.spent()));
    }
}
