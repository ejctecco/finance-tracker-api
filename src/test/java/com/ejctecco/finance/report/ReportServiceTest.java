package com.ejctecco.finance.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ejctecco.finance.common.error.BadRequestException;
import com.ejctecco.finance.report.ReportRepository.MonthTotals;
import com.ejctecco.finance.report.dto.MonthlySummaryResponse;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ReportServiceTest {

    private ReportRepository repository;
    private ReportService service;

    @BeforeEach
    void setUp() {
        repository = mock(ReportRepository.class);
        service = new ReportService(repository);
    }

    @Test
    void fillsEmptyMonthsWithZeroAndComputesNet() {
        when(repository.monthlyTotals(1L, YearMonth.of(2026, 1), YearMonth.of(2026, 4)))
                .thenReturn(Map.of(
                        YearMonth.of(2026, 1), new MonthTotals(new BigDecimal("100.50"), new BigDecimal("40.25")),
                        YearMonth.of(2026, 4), new MonthTotals(new BigDecimal("0.00"), new BigDecimal("10.00"))));

        List<MonthlySummaryResponse> result = service.monthlySummary(1L, "2026-01", "2026-04");

        assertThat(result).extracting(MonthlySummaryResponse::month)
                .containsExactly("2026-01", "2026-02", "2026-03", "2026-04");
        assertThat(result.get(0).net()).isEqualByComparingTo("60.25");
        assertThat(result.get(1).income()).isEqualTo(new BigDecimal("0.00"));
        assertThat(result.get(2).net()).isEqualTo(new BigDecimal("0.00"));
        assertThat(result.get(3).net()).isEqualByComparingTo("-10.00");
    }

    @Test
    void crossesYearBoundary() {
        when(repository.monthlyTotals(any(Long.class), any(), any())).thenReturn(Map.of());

        assertThat(service.monthlySummary(1L, "2025-11", "2026-02")).extracting(MonthlySummaryResponse::month)
                .containsExactly("2025-11", "2025-12", "2026-01", "2026-02");
    }

    @Test
    void singleMonthRangeIsAllowed() {
        when(repository.monthlyTotals(any(Long.class), any(), any())).thenReturn(Map.of());

        assertThat(service.monthlySummary(1L, "2026-05", "2026-05")).hasSize(1);
    }

    @Test
    void exactlyTwentyFourMonthsInclusiveIsAllowed() {
        when(repository.monthlyTotals(any(Long.class), any(), any())).thenReturn(Map.of());

        assertThat(service.monthlySummary(1L, "2024-01", "2025-12")).hasSize(24);
    }

    @Test
    void twentyFiveMonthsIsRejected() {
        assertThatThrownBy(() -> service.monthlySummary(1L, "2024-01", "2026-01"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void fromAfterToIsRejected() {
        assertThatThrownBy(() -> service.monthlySummary(1L, "2026-03", "2026-02"))
                .isInstanceOf(BadRequestException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-13", "2026-00", "2026-1", "26-01", "2026/01", "2026-01-01", "abc", ""})
    void malformedMonthsAreRejected(String bad) {
        assertThatThrownBy(() -> service.expensesByCategory(1L, bad)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.monthlySummary(1L, bad, "2026-01")).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.monthlySummary(1L, "2026-01", bad)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void nullMonthIsRejected() {
        assertThatThrownBy(() -> service.expensesByCategory(1L, null)).isInstanceOf(BadRequestException.class);
    }
}
