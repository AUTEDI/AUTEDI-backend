package com.ceos24.autedi.domain.student.service;

import com.ceos24.autedi.domain.correction.entity.FeedbackTaxonomy;
import com.ceos24.autedi.domain.student.dto.response.MonthlyGrowthReportResponse.Area;
import com.ceos24.autedi.domain.student.dto.response.MonthlyGrowthReportResponse.Comparison;
import com.ceos24.autedi.domain.student.dto.response.MonthlyGrowthReportResponse.ComparisonStatus;
import com.ceos24.autedi.domain.student.dto.response.MonthlyGrowthReportResponse.Month;
import com.ceos24.autedi.domain.student.service.GrowthReportCalculator.MonthlySample;
import com.ceos24.autedi.domain.worksheet.entity.CorrectionArea;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

final class MonthlyGrowthReportCalculator {
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private final Map<CorrectionArea, AreaTotals> totals = new EnumMap<>(CorrectionArea.class);

    MonthlyGrowthReportCalculator() {
        FeedbackTaxonomy.AREAS.forEach(area -> totals.put(area, new AreaTotals()));
    }

    void add(MonthlySample sample) {
        if (sample.sentenceCount() == null || sample.sentenceCount() == 0) return;
        sample.errors().forEach((area, errors) -> totals.get(area).add(errors, sample.sentenceCount()));
    }

    Month summarize(YearMonth month, LocalDate to, boolean partialMonth, int completedCount) {
        var areas = FeedbackTaxonomy.AREAS.stream()
                .map(area -> totals.get(area).summarize(area))
                .toList();
        return new Month(month.toString(), month.atDay(1), to, partialMonth, completedCount, areas);
    }

    static List<Comparison> compare(Month base, Month target) {
        return IntStream.range(0, base.areas().size())
                .mapToObj(
                        index -> compare(base.areas().get(index), target.areas().get(index)))
                .toList();
    }

    private static Comparison compare(Area base, Area target) {
        BigDecimal baseRate = base.errorsPer100Sentences();
        BigDecimal targetRate = target.errorsPer100Sentences();
        if (baseRate == null || targetRate == null) {
            return new Comparison(base.area(), baseRate, targetRate, null, ComparisonStatus.NO_DATA);
        }
        if (base.errorCount() == 0) {
            return new Comparison(base.area(), baseRate, targetRate, null, ComparisonStatus.ZERO_BASE);
        }
        // 두 오류율의 원래 분수를 통분해 표시용 반올림이 증감률에 섞이지 않게 한다.
        var baseNumerator = BigDecimal.valueOf(base.errorCount()).multiply(BigDecimal.valueOf(target.sentenceCount()));
        var targetNumerator =
                BigDecimal.valueOf(target.errorCount()).multiply(BigDecimal.valueOf(base.sentenceCount()));
        var percent = targetNumerator
                .subtract(baseNumerator)
                .multiply(HUNDRED)
                .divide(baseNumerator, 2, RoundingMode.HALF_UP);
        return new Comparison(base.area(), baseRate, targetRate, percent, ComparisonStatus.AVAILABLE);
    }

    private static final class AreaTotals {
        private long errors, sentences;
        private int samples;

        void add(int errors, int sentences) {
            this.errors += errors;
            this.sentences += sentences;
            samples++;
        }

        Area summarize(CorrectionArea area) {
            if (samples == 0) return new Area(area, null, 0, 0, null);
            var rate = BigDecimal.valueOf(errors)
                    .multiply(HUNDRED)
                    .divide(BigDecimal.valueOf(sentences), 2, RoundingMode.HALF_UP);
            return new Area(area, errors, sentences, samples, rate);
        }
    }
}
