package com.ejctecco.finance.budget;

import com.ejctecco.finance.budget.dto.BudgetResponse;
import com.ejctecco.finance.common.web.Money;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
public class BudgetMapper {

    public BudgetResponse toResponse(BudgetView view) {
        Budget b = view.budget();
        BigDecimal amount = Money.scale(b.getAmount());
        BigDecimal spent = Money.scale(view.spent());
        return new BudgetResponse(
                b.getId(),
                b.getCategoryId(),
                view.categoryName(),
                BudgetMonth.format(b.getBudgetMonth()),
                amount,
                spent,
                BudgetCalculator.remaining(amount, spent),
                BudgetCalculator.percentUsed(amount, spent));
    }
}
