package com.ceos24.autedi.domain.student.controller;

import com.ceos24.autedi.domain.student.dto.request.GrowthReportRequest;
import com.ceos24.autedi.domain.student.service.StudentGrowthService;
import com.ceos24.autedi.global.response.ApiResponse;
import com.ceos24.autedi.global.security.CustomUserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "10. Student", description = "학생 성장리포트")
@RestController
@RequestMapping("/api/v1/students/{studentId}/growth-report")
@PreAuthorize("hasAnyRole('DIRECTOR', 'TEACHER')")
@RequiredArgsConstructor
public class StudentGrowthController {
    private final StudentGrowthService service;

    @GetMapping
    @Operation(
            summary = "학생 성장 그래프 조회",
            description = "months=2/3/6 또는 baseMonth와 compareMonth를 보내면 100문장당 월별 집계를 조회합니다. "
                    + "두 달의 비교에는 영역별 증감률을 포함합니다. 기존 period와 area는 첨삭 건별 조회에 사용합니다.")
    public ResponseEntity<ApiResponse<?>> getReport(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserPrincipal principal,
            @PathVariable Long studentId,
            @Valid @ModelAttribute GrowthReportRequest request) {
        if (request.monthly()) {
            return ResponseEntity.ok(
                    ApiResponse.onSuccess(service.getMonthlyReport(principal.academyId(), studentId, request)));
        }
        return ResponseEntity.ok(ApiResponse.onSuccess(service.getReport(principal.academyId(), studentId, request)));
    }
}
