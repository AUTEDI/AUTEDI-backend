package com.ceos24.autedi.domain.student.dto.response;

import com.ceos24.autedi.domain.worksheet.entity.CorrectionArea;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record MonthlyGrowthReportResponse(
        Long studentId,
        OffsetDateTime asOf,
        String baseMonth,
        String compareMonth,
        List<Month> months,
        List<Comparison> comparison) {
    public record Month(
            String month,
            LocalDate from,
            LocalDate to,
            boolean isPartialMonth,
            int completedWorksheetCount,
            List<Area> areas) {}

    public record Area(
            CorrectionArea area,
            Long errorCount,
            long sentenceCount,
            int sampleWorksheetCount,
            BigDecimal errorsPer100Sentences) {}

    public record Comparison(
            CorrectionArea area,
            BigDecimal baseRate,
            BigDecimal compareRate,
            BigDecimal changePercent,
            ComparisonStatus status) {}

    public enum ComparisonStatus {
        AVAILABLE,
        NO_DATA,
        ZERO_BASE
    }
}
