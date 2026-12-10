package com.ceos24.autedi.domain.student.dto.response;

import com.ceos24.autedi.domain.student.entity.Student;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "학생 목록 항목")
public record StudentSummaryResponse(
        @Schema(description = "학생 고유 ID", example = "1") Long studentId,
        @Schema(description = "학생 이름", example = "김학생") String name,
        @Schema(description = "학년", example = "초등 3") String grade,
        @Schema(description = "반. 미배정이면 null", example = "오후반") String className,
        Long gradeId,
        Long classId,
        @Schema(description = "학생 삭제 여부. 현재 작업 이력에서 프로필 이동 가능 여부 판단") boolean deleted) {

    /** 삭제 여부를 기록하지 않던 과거 snapshot도 같은 DTO로 읽는다. 응답 타입은 boolean으로 유지한다. */
    @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
    public static StudentSummaryResponse fromJson(
            @JsonProperty("studentId") Long studentId,
            @JsonProperty("name") String name,
            @JsonProperty("grade") String grade,
            @JsonProperty("className") String className,
            @JsonProperty("gradeId") Long gradeId,
            @JsonProperty("classId") Long classId,
            @JsonProperty("deleted") Boolean deleted) {
        return new StudentSummaryResponse(
                studentId, name, grade, className, gradeId, classId, Boolean.TRUE.equals(deleted));
    }

    public static StudentSummaryResponse from(Student student) {
        String className = student.getClassName();
        return new StudentSummaryResponse(
                student.getId(),
                student.getName(),
                student.getGrade(),
                className == null || className.isBlank() ? null : className,
                student.getGradeId(),
                student.getClassId(),
                student.isDeleted());
    }
}
