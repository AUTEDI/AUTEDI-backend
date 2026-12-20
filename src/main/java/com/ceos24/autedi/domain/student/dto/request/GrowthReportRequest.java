package com.ceos24.autedi.domain.student.dto.request;

import com.ceos24.autedi.domain.correction.entity.FeedbackTaxonomy;
import com.ceos24.autedi.domain.worksheet.entity.CorrectionArea;
import com.ceos24.autedi.global.exception.CustomException;
import com.ceos24.autedi.global.exception.ErrorCode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.IntStream;

public record GrowthReportRequest(
        @Schema(description = "1M / 3M / 6M / ALL. 생략하면 3M", example = "3M")
                @Pattern(regexp = "1M|3M|6M|ALL", message = "기간은 1M, 3M, 6M, ALL 중 하나여야 합니다.")
                String period,
        @Schema(description = "첨삭 건별 조회의 영역 필터. 생략하면 네 영역 모두 반환") CorrectionArea area,
        @Schema(description = "이번 달을 포함한 2 / 3 / 6개 달력 월. 2는 기본 월 비교", example = "6")
                @Pattern(regexp = "2|3|6", message = "월별 기간은 2, 3, 6 중 하나여야 합니다.")
                String months,
        @Schema(description = "비교 기준 월", example = "2026-09")
                @Pattern(regexp = CALENDAR_MONTH, message = "월은 YYYY-MM 형식이어야 합니다.")
                String baseMonth,
        @Schema(description = "비교 대상 월", example = "2026-11")
                @Pattern(regexp = CALENDAR_MONTH, message = "월은 YYYY-MM 형식이어야 합니다.")
                String compareMonth) {
    private static final String CALENDAR_MONTH = "(?!0000)[0-9]{4}-(0[1-9]|1[0-2])";

    public GrowthReportRequest {
        area = FeedbackTaxonomy.canonical(area);
    }

    public String worksheetPeriod() {
        return period == null ? "3M" : period;
    }

    public LocalDate from(LocalDate today) {
        return switch (worksheetPeriod()) {
            case "1M" -> today.minusMonths(1);
            case "3M" -> today.minusMonths(3);
            case "6M" -> today.minusMonths(6);
            case "ALL" -> null;
            default -> throw new CustomException(ErrorCode.INVALID_INPUT_VALUE, "기간은 1M, 3M, 6M, ALL 중 하나여야 합니다.");
        };
    }

    public boolean monthly() {
        return months != null || baseMonth != null || compareMonth != null;
    }

    public List<YearMonth> selectedMonths(YearMonth currentMonth) {
        if (period != null || area != null) {
            throw new CustomException(ErrorCode.INVALID_INPUT_VALUE, "월별 조회에는 period와 area를 사용할 수 없습니다.");
        }
        if (months != null) {
            if (baseMonth != null || compareMonth != null) {
                throw new CustomException(ErrorCode.INVALID_INPUT_VALUE, "months와 비교 월을 함께 사용할 수 없습니다.");
            }
            int count = Integer.parseInt(months);
            var first = currentMonth.minusMonths(count - 1L);
            return IntStream.range(0, count).mapToObj(first::plusMonths).toList();
        }
        if (baseMonth == null || compareMonth == null) {
            throw new CustomException(ErrorCode.INVALID_INPUT_VALUE, "기준 월과 비교 대상 월을 함께 입력해야 합니다.");
        }
        var base = YearMonth.parse(baseMonth);
        var compare = YearMonth.parse(compareMonth);
        if (base.equals(compare) || base.isAfter(currentMonth) || compare.isAfter(currentMonth)) {
            throw new CustomException(ErrorCode.INVALID_INPUT_VALUE, "이번 달까지의 서로 다른 두 달을 선택해야 합니다.");
        }
        return List.of(base, compare);
    }
}
