package com.ceos24.autedi.domain.student.service;

import com.ceos24.autedi.domain.correction.entity.FeedbackTaxonomy;
import com.ceos24.autedi.domain.student.dto.request.GrowthReportRequest;
import com.ceos24.autedi.domain.student.dto.response.GrowthReportResponse;
import com.ceos24.autedi.domain.student.dto.response.GrowthReportResponse.*;
import com.ceos24.autedi.domain.student.dto.response.MonthlyGrowthReportResponse;
import com.ceos24.autedi.domain.student.repository.GrowthTranscriptionRow;
import com.ceos24.autedi.domain.student.repository.StudentGrowthRepository;
import com.ceos24.autedi.domain.student.repository.StudentRepository;
import com.ceos24.autedi.domain.worksheet.dto.response.ReviewResponse;
import com.ceos24.autedi.domain.worksheet.entity.WorksheetSaveStatus;
import com.ceos24.autedi.domain.worksheet.entity.WorksheetSavedResult;
import com.ceos24.autedi.domain.worksheet.service.WorksheetSnapshotCodec;
import com.ceos24.autedi.global.exception.CustomException;
import com.ceos24.autedi.global.exception.ErrorCode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudentGrowthService {
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private final StudentRepository students;
    private final StudentGrowthRepository growth;

    public GrowthReportResponse getReport(Long academyId, Long studentId, GrowthReportRequest request) {
        requireStudent(academyId, studentId);
        LocalDate today = LocalDate.now(SEOUL);
        LocalDate from = request.from(today);
        var saved = growth.findCompleted(
                academyId,
                studentId,
                from == null ? null : from.atStartOfDay(),
                today.plusDays(1).atStartOfDay());
        var byGeneration = loadTranscriptions(academyId, saved);
        List<Point> points = new ArrayList<>();
        for (var row : saved) {
            try {
                var review = validatedReview(row, studentId);
                Long generationId = sourceGenerationId(row);
                points.add(GrowthReportCalculator.calculate(
                        review,
                        generationId,
                        row.getSourceFileHash(),
                        byGeneration.getOrDefault(generationId, List.of()),
                        request.area()));
            } catch (CustomException | IllegalArgumentException | NullPointerException e) {
                logUnavailable(row, studentId, e);
                points.add(unreadable(row));
            }
        }
        var series = FeedbackTaxonomy.AREAS.stream()
                .filter(area -> request.area() == null || request.area() == area)
                .map(area -> {
                    int count = (int) points.stream()
                            .filter(p ->
                                    p.areas().stream().anyMatch(a -> a.area() == area && a.errorsPer100Words() != null))
                            .count();
                    return new SeriesStatus(
                            area,
                            count,
                            points.isEmpty()
                                    ? DataStatus.EMPTY
                                    : count < 2 ? DataStatus.INSUFFICIENT_DATA : DataStatus.AVAILABLE);
                })
                .toList();
        int comparable = series.stream()
                .mapToInt(SeriesStatus::comparablePointCount)
                .max()
                .orElse(0);
        int unavailable = (int) points.stream()
                .filter(p -> p.aggregationStatus() == AggregationStatus.UNREADABLE_SNAPSHOT)
                .count();
        DataStatus status = points.isEmpty()
                ? DataStatus.EMPTY
                : comparable < 2 ? DataStatus.INSUFFICIENT_DATA : DataStatus.AVAILABLE;
        return new GrowthReportResponse(
                studentId,
                request.worksheetPeriod(),
                request.area(),
                from,
                today,
                "CONFIRMED_FEEDBACK_V1",
                status,
                2,
                comparable,
                unavailable,
                List.copyOf(points),
                series);
    }

    public MonthlyGrowthReportResponse getMonthlyReport(Long academyId, Long studentId, GrowthReportRequest request) {
        requireStudent(academyId, studentId);
        var asOf = OffsetDateTime.now(SEOUL);
        var today = asOf.toLocalDate();
        var months = request.selectedMonths(YearMonth.from(today)).stream()
                .map(month -> summarizeMonth(academyId, studentId, month, today))
                .toList();
        if (months.size() == 2) {
            var base = months.get(0);
            var target = months.get(1);
            return new MonthlyGrowthReportResponse(
                    studentId,
                    asOf,
                    base.month(),
                    target.month(),
                    months,
                    MonthlyGrowthReportCalculator.compare(base, target));
        }
        return new MonthlyGrowthReportResponse(studentId, asOf, null, null, months, List.of());
    }

    private MonthlyGrowthReportResponse.Month summarizeMonth(
            Long academyId, Long studentId, YearMonth month, LocalDate today) {
        boolean currentMonth = month.equals(YearMonth.from(today));
        var to = currentMonth ? today : month.atEndOfMonth();
        var saved = growth.findCompleted(
                academyId,
                studentId,
                month.atDay(1).atStartOfDay(),
                to.plusDays(1).atStartOfDay());
        var byGeneration = loadTranscriptions(academyId, saved);
        var calculator = new MonthlyGrowthReportCalculator();
        for (var row : saved) {
            try {
                var review = validatedReview(row, studentId);
                var generationId = sourceGenerationId(row);
                var sample = GrowthReportCalculator.monthlySample(
                        review,
                        generationId,
                        row.getSourceFileHash(),
                        byGeneration.getOrDefault(generationId, List.of()));
                if (Integer.valueOf(0).equals(sample.sentenceCount())) {
                    log.warn("[growth] 분석 문장 수가 0인 저장본: worksheetId={}, studentId={}", row.getWorksheetId(), studentId);
                }
                calculator.add(sample);
            } catch (CustomException | IllegalArgumentException | NullPointerException e) {
                logUnavailable(row, studentId, e);
            }
        }
        return calculator.summarize(month, to, currentMonth, saved.size());
    }

    private void requireStudent(Long academyId, Long studentId) {
        students.findByIdAndAcademyId(studentId, academyId)
                .orElseThrow(() -> new CustomException(ErrorCode.STUDENT_NOT_FOUND));
    }

    private Map<Long, List<GrowthTranscriptionRow>> loadTranscriptions(
            Long academyId, List<WorksheetSavedResult> saved) {
        var generationIds = saved.stream()
                .map(StudentGrowthService::sourceGenerationId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        List<GrowthTranscriptionRow> transcripts = new ArrayList<>();
        for (int i = 0; i < generationIds.size(); i += 500) {
            transcripts.addAll(growth.findTranscriptions(
                    academyId, generationIds.subList(i, Math.min(i + 500, generationIds.size()))));
        }
        return transcripts.stream().collect(Collectors.groupingBy(GrowthTranscriptionRow::generationId));
    }

    private static Long sourceGenerationId(WorksheetSavedResult saved) {
        return saved.getSourceGeneration() == null
                ? null
                : saved.getSourceGeneration().getId();
    }

    private ReviewResponse validatedReview(WorksheetSavedResult row, Long studentId) {
        var review = WorksheetSnapshotCodec.decode(row).review();
        var w = row.getWorksheet();
        if (review.worksheet() == null
                || !Objects.equals(review.worksheet().id(), w.getId())
                || review.worksheet().saveStatus() != WorksheetSaveStatus.COMPLETED
                || !Objects.equals(review.worksheet().completedAt(), w.getCompletedAt())
                || review.worksheet().student() == null
                || !Objects.equals(review.worksheet().student().studentId(), studentId)
                || !Objects.equals(w.getFileHash(), row.getSourceFileHash())) {
            throw new IllegalArgumentException("최종 저장 메타데이터 불일치");
        }
        return review;
    }

    private void logUnavailable(WorksheetSavedResult row, Long studentId, RuntimeException e) {
        log.warn(
                "[growth] 저장본 집계 실패: worksheetId={}, studentId={}, reason={}",
                row.getWorksheetId(),
                studentId,
                e.toString(),
                e);
    }

    private Point unreadable(WorksheetSavedResult saved) {
        var w = saved.getWorksheet();
        return GrowthReportCalculator.unreadable(w.getId(), w.getTitle(), w.getCompletedAt());
    }
}
