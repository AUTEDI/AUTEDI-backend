package com.ceos24.autedi.global.exception;

import com.ceos24.autedi.global.response.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.slf4j.event.Level;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode implements BaseErrorCode {

    // Common
    INVALID_INPUT_VALUE(HttpStatus.BAD_REQUEST, "COMMON_001", "요청 값이 올바르지 않습니다.", Level.INFO),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "COMMON_002", "허용되지 않은 HTTP 메서드입니다.", Level.WARN),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "COMMON_003", "서버 내부 오류가 발생했습니다.", Level.ERROR),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "COMMON_429", "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.", Level.WARN),

    // Auth & Security
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "AUTH_001", "인증이 필요합니다.", Level.INFO),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "AUTH_002", "접근 권한이 없습니다.", Level.WARN),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "AUTH_003", "유효하지 않은 토큰입니다.", Level.WARN),
    EXPIRED_TOKEN(HttpStatus.UNAUTHORIZED, "AUTH_004", "만료된 토큰입니다.", Level.INFO),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "AUTH_005", "이메일 또는 비밀번호가 올바르지 않습니다.", Level.WARN),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "AUTH_006", "존재하지 않는 회원입니다.", Level.INFO),
    USER_INACTIVE(HttpStatus.FORBIDDEN, "AUTH_007", "비활성화된 계정입니다.", Level.WARN),
    USER_LOCKED(HttpStatus.FORBIDDEN, "AUTH_008", "잠금 처리된 계정입니다.", Level.WARN),
    ALREADY_REGISTERED_EMAIL(HttpStatus.CONFLICT, "AUTH_009", "이미 가입된 이메일입니다.", Level.INFO),
    CURRENT_PASSWORD_MISMATCH(HttpStatus.BAD_REQUEST, "AUTH_010", "현재 비밀번호가 일치하지 않습니다.", Level.INFO),
    SAME_AS_CURRENT_PASSWORD(HttpStatus.BAD_REQUEST, "AUTH_011", "새 비밀번호는 현재 비밀번호와 달라야 합니다.", Level.INFO),
    USER_RESIGNED(HttpStatus.FORBIDDEN, "AUTH_012", "퇴사 처리된 계정입니다. 관리자에게 문의해 주세요.", Level.WARN),
    ALREADY_RESIGNED(HttpStatus.CONFLICT, "AUTH_013", "이미 퇴사 처리된 계정입니다.", Level.INFO),

    // QR Login
    QR_SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "QR_001", "유효하지 않은 QR입니다.", Level.INFO),
    QR_SESSION_EXPIRED(HttpStatus.GONE, "QR_002", "만료된 QR입니다. 새로 생성해 주세요.", Level.INFO),
    QR_SESSION_INVALID_STATE(HttpStatus.CONFLICT, "QR_003", "이미 사용되었거나 처리할 수 없는 QR 상태입니다.", Level.INFO),
    QR_TARGET_MISMATCH(HttpStatus.FORBIDDEN, "QR_004", "이 QR로 업로드할 수 있는 작업이 아닙니다.", Level.WARN),
    QR_USER_MISMATCH(HttpStatus.FORBIDDEN, "QR_005", "다른 계정으로 로그인된 기기입니다. 데스크톱 승인 방식으로 QR 로그인을 진행해 주세요.", Level.WARN),
    QR_ALREADY_UPLOADED(HttpStatus.CONFLICT, "QR_006", "이 QR로는 이미 사진을 올렸습니다. 새 QR을 생성해 주세요.", Level.INFO),
    QR_SINGLE_FILE_ONLY(HttpStatus.BAD_REQUEST, "QR_007", "QR로는 사진을 한 장만 올릴 수 있습니다.", Level.INFO),

    // Academy
    ACADEMY_NOT_FOUND(HttpStatus.NOT_FOUND, "ACADEMY_001", "존재하지 않는 학원입니다.", Level.WARN),
    ACADEMY_SUBSCRIPTION_INACTIVE(HttpStatus.FORBIDDEN, "ACADEMY_002", "학원 유료 구독이 활성 상태가 아닙니다.", Level.WARN),
    ACADEMY_GRADE_NOT_FOUND(HttpStatus.NOT_FOUND, "ACADEMY_003", "학년을 찾을 수 없거나 접근 권한이 없습니다.", Level.WARN),
    ACADEMY_GRADE_DISABLED(HttpStatus.CONFLICT, "ACADEMY_004", "현재 사용하지 않는 학년입니다.", Level.INFO),
    ACADEMY_GRADE_DUPLICATE(HttpStatus.CONFLICT, "ACADEMY_005", "같은 이름의 학년이 있습니다.", Level.INFO),
    ACADEMY_CLASS_NOT_FOUND(HttpStatus.NOT_FOUND, "ACADEMY_006", "반을 찾을 수 없거나 접근 권한이 없습니다.", Level.WARN),
    ACADEMY_CLASS_DUPLICATE(HttpStatus.CONFLICT, "ACADEMY_007", "같은 이름의 반이 있습니다.", Level.INFO),
    ACADEMY_CLASS_IN_USE(HttpStatus.CONFLICT, "ACADEMY_008", "학생이 배정된 반은 삭제할 수 없습니다.", Level.INFO),

    // Student
    STUDENT_NOT_FOUND(HttpStatus.NOT_FOUND, "STUDENT_001", "학생을 찾을 수 없거나 접근 권한이 없습니다.", Level.WARN),
    STUDENT_DUPLICATE_CANDIDATES(HttpStatus.CONFLICT, "STUDENT_002", "같은 이름의 학생이 있습니다. 기존 학생을 확인해 주세요.", Level.INFO),
    STUDENT_MEMO_NOT_FOUND(HttpStatus.NOT_FOUND, "STUDENT_003", "학생 메모를 찾을 수 없거나 접근 권한이 없습니다.", Level.WARN),

    // Invitation
    INVALID_INVITATION_TOKEN(HttpStatus.NOT_FOUND, "INVITATION_001", "유효하지 않은 초대 토큰입니다.", Level.WARN),
    EXPIRED_INVITATION_TOKEN(HttpStatus.GONE, "INVITATION_002", "만료된 초대 링크입니다.", Level.INFO),
    ALREADY_USED_INVITATION(HttpStatus.BAD_REQUEST, "INVITATION_003", "이미 사용되었거나 취소된 초대 링크입니다.", Level.INFO),
    INVITATION_EMAIL_MISMATCH(HttpStatus.BAD_REQUEST, "INVITATION_004", "초대받은 이메일과 가입 요청 이메일이 일치하지 않습니다.", Level.WARN),

    // Worksheet & File
    PRECONDITION_FAILED(
            HttpStatus.PRECONDITION_FAILED, "COMMON_412", "데이터 버전이 변경되었습니다. 최신 데이터를 조회한 후 다시 시도해 주세요.", Level.INFO),
    WORKSHEET_NOT_FOUND(HttpStatus.NOT_FOUND, "WORKSHEET_001", "학습지를 찾을 수 없거나 접근 권한이 없습니다.", Level.WARN),
    INVALID_WORKSHEET_STATE(HttpStatus.CONFLICT, "WORKSHEET_002", "현재 학습지 상태에서는 요청한 작업을 수행할 수 없습니다.", Level.WARN),
    WORKSHEET_COMPLETED(HttpStatus.CONFLICT, "WORKSHEET_003", "완료된 학습지는 수정할 수 없습니다.", Level.INFO),
    SAVED_RESULT_NOT_FOUND(HttpStatus.NOT_FOUND, "WORKSHEET_006", "저장본이 없습니다.", Level.INFO),
    SAVED_RESULT_CONFLICT(HttpStatus.CONFLICT, "WORKSHEET_004", "저장본의 원본 또는 AI 생성 작업이 현재 학습지와 다릅니다.", Level.WARN),
    SAVED_RESULT_UNREADABLE(HttpStatus.INTERNAL_SERVER_ERROR, "WORKSHEET_005", "저장본을 읽거나 복원할 수 없습니다.", Level.ERROR),
    EMPTY_FILE(HttpStatus.BAD_REQUEST, "FILE_001", "업로드할 파일이 비어 있습니다.", Level.INFO),
    UNSUPPORTED_FILE_TYPE(
            HttpStatus.UNSUPPORTED_MEDIA_TYPE,
            "FILE_002",
            "이번 연동은 JPG/JPEG·PNG 이미지 한 장만 지원합니다. PDF는 지원하지 않습니다.",
            Level.INFO),
    FILE_STORAGE_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "FILE_003", "파일 저장 중 오류가 발생했습니다.", Level.ERROR),
    INVALID_IMAGE(HttpStatus.BAD_REQUEST, "FILE_004", "이미지 형식 또는 EXIF 정보를 읽을 수 없습니다.", Level.WARN),
    FILE_TOO_LARGE(HttpStatus.valueOf(413), "FILE_005", "이미지 또는 보정 PNG가 크기 제한을 초과했습니다.", Level.WARN),
    FILE_NOT_FOUND(HttpStatus.NOT_FOUND, "FILE_006", "파일을 찾을 수 없습니다.", Level.WARN),
    IMAGE_NOT_PREPARED(HttpStatus.CONFLICT, "FILE_007", "보정 PNG가 없는 기존 이미지입니다. 파일을 다시 업로드하거나 교체해 주세요.", Level.WARN),

    // Generation
    GENERATION_IN_PROGRESS(HttpStatus.CONFLICT, "GENERATION_001", "이미 생성 작업이 진행 중입니다.", Level.INFO),
    ALREADY_GENERATED(HttpStatus.CONFLICT, "GENERATION_002", "이미 생성이 완료된 학습지입니다.", Level.INFO),
    GENERATION_NOT_FOUND(HttpStatus.NOT_FOUND, "GENERATION_003", "생성 작업을 찾을 수 없습니다.", Level.WARN),
    NO_SETTINGS_SELECTED(HttpStatus.BAD_REQUEST, "GENERATION_004", "첨삭 영역을 최소 한 개 선택해 주세요.", Level.INFO),
    TRANSCRIPTION_NOT_FOUND(HttpStatus.NOT_FOUND, "TRANSCRIPTION_001", "전사문을 찾을 수 없습니다.", Level.WARN),
    GENERATION_RESULT_NOT_FOUND(HttpStatus.NOT_FOUND, "GENERATION_006", "생성 결과 기록을 찾을 수 없습니다.", Level.WARN),
    CANNOT_RETRY_GENERATION(HttpStatus.CONFLICT, "GENERATION_005", "재시도할 수 없는 작업 상태이거나 파일/설정이 변경되었습니다.", Level.WARN),
    GENERATION_REQUEST_CONFLICT(HttpStatus.CONFLICT, "GENERATION_007", "다른 생성·재시도 요청에 사용된 멱등키입니다.", Level.WARN),
    AI_CONTRACT_NOT_READY(
            HttpStatus.SERVICE_UNAVAILABLE, "GENERATION_008", "선택한 AI 계약의 서비스 생성 경로가 아직 연결되지 않았습니다.", Level.ERROR),

    // Student insight (manual generation)
    INSIGHT_BUSY(HttpStatus.SERVICE_UNAVAILABLE, "INSIGHT_001", "AI 작업이 처리 중입니다. 잠시 후 다시 시도해 주세요.", Level.ERROR),
    INSIGHT_NOT_CONFIGURED(HttpStatus.SERVICE_UNAVAILABLE, "INSIGHT_002", "인사이트 AI 연결 설정을 확인해 주세요.", Level.ERROR),
    INSIGHT_GENERATION_FAILED(HttpStatus.BAD_GATEWAY, "INSIGHT_003", "인사이트 생성에 실패했습니다. 다시 시도해 주세요.", Level.ERROR),
    INSIGHT_INVALID_RESPONSE(HttpStatus.BAD_GATEWAY, "INSIGHT_004", "인사이트 응답을 검증할 수 없습니다. 다시 시도해 주세요.", Level.ERROR),
    INSIGHT_INPUT_CHANGED(HttpStatus.CONFLICT, "INSIGHT_005", "분석 대상이 변경되었습니다. 최신 자료로 다시 요청해 주세요.", Level.WARN),
    INSIGHT_RESULT_UNREADABLE(HttpStatus.INTERNAL_SERVER_ERROR, "INSIGHT_006", "저장한 인사이트를 읽을 수 없습니다.", Level.ERROR),
    INSIGHT_INPUT_TOO_LARGE(HttpStatus.UNPROCESSABLE_ENTITY, "INSIGHT_007", "분석 입력량이 허용 범위를 초과했습니다.", Level.WARN),

    // Correction
    CORRECTION_NOT_FOUND(HttpStatus.NOT_FOUND, "CORRECTION_001", "첨삭 항목을 찾을 수 없습니다.", Level.WARN),
    CANNOT_MODIFY_DELETED_CORRECTION(HttpStatus.CONFLICT, "CORRECTION_002", "삭제된 첨삭 항목은 수정할 수 없습니다.", Level.WARN),

    // Comment
    COMMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "COMMENT_001", "코멘트를 찾을 수 없거나 이미 삭제되었습니다.", Level.WARN),
    COMMENT_PAGE_MISMATCH(HttpStatus.BAD_REQUEST, "COMMENT_002", "코멘트 영역의 페이지가 대상 페이지와 일치하지 않습니다.", Level.INFO),
    PAGE_NOT_FOUND(HttpStatus.NOT_FOUND, "PAGE_001", "해당 페이지를 찾을 수 없습니다.", Level.WARN);

    private final HttpStatus status;
    private final String code;
    private final String message;
    private final Level logLevel;
}
