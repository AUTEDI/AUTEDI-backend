# ERD v4 (기능명세서 v2 반영)

- **DBMS**: MySQL 8.0+ (InnoDB, `utf8mb4_0900_ai_ci`)
- **작성 기준**:
    1. **회원/인증 도메인**: 학원(유료 서비스 구독 단위), 최고 관리자(원장 - 개발자 직접 부여), 원장의 이메일 초대를 통한 선생님 회원가입, 이메일 기반 로그인
    2. **학습지/AI 첨삭 도메인**: 학습지 업로드 / 첨삭 설정(4개 영역 · 2개 수준) / AI 첨삭 생성 / 첨삭 검토 및 수정 / 교사 코멘트 API (총 19개 엔드포인트)
    3. **학생/학습지 공통 모델 (B1)**: 학생 기본 정보, 학습지 제목·학생 연결·업무 저장 상태·저장 시각·저장자·삭제 시각 (구현된 엔티티 및 변경 SQL 기준)
    4. **마지막 저장본 (B5–B6)**: 학습지별 마지막 명시적 임시·최종 저장본 한 개, 저장 버전·저장자·원본 연결 및 편집 복원 데이터
    5. **피드백 분류 및 성장 집계 (B8)**: 교사 코멘트의 종류·대표 영역·오류 종류·보충 대상 카드 연결, 저장 JSON v1/v2 호환
    6. **수동 AI 인사이트 (B10·B11)**: 학생별 최신 인사이트·수업 추천 한 개, 입력 식별값·후보 근거·생성자·분석 범위 보관
    7. **학원 학년·반 설정**: 학원별 기본·추가 학년 사용 여부, 반 목록 관리, 학생의 학년/반 ID 연결 및 기존 데이터 이관
    8. **학생·메모 삭제 및 메모 수정**: 학생 삭제 상태·반 배정 해제, 기존 메모 테이블의 수정/삭제 시각 추가. 이력·첨삭 snapshot 보존
    9. **QR 로그인·사진 업로드 연계 (v4 반영)**: QR 세션 테이블 `qr_session`, 리프레시 토큰의 QR 연결 표시 `refresh_tokens.qr_session_id`
    10. **AI 생성 계약 v1.1 (v4 반영)**: 확정 전사문 `worksheet_transcriptions`, 최초 응답·검증 결과 아카이브 `worksheet_generation_results`, 생성 작업의 실행 프로필·재시도 원본·전사 연결, 첨삭 카드의 v1.1 상세·적용 여부
    11. **선생님 프로필·코멘트 색상 (v4 반영)**: `users.phone_number`·`hire_date`, `comments.color`

---

## 1. 전체 통합 ERD 구조도 (Mermaid)

```mermaid
erDiagram
    academies ||--o{ users : "1:N (소속 원장/선생님)"
    academies ||--o{ user_invitations : "1:N (학원 초대장)"
    academies ||--o{ worksheets : "1:N (학원 소유 학습지)"
    academies ||--o{ students : "1:N (소속 학생)"
    students ||--o{ student_memos : "1:N (학생 메모)"
    users ||--o{ student_memos : "1:N (메모 작성자)"
    academies ||--o{ academy_grades : "1:N (사용 학년 설정)"
    academies ||--o{ academy_classes : "1:N (학원 반)"
    academy_grades |o--o{ students : "1:N (학년 선택, 이관 전 NULL 허용)"
    academy_classes |o--o{ students : "1:N (반 선택, 미배정 NULL)"

    users ||--o{ user_invitations : "1:N (원장이 초대 발송)"
    users ||--o{ refresh_tokens : "1:N (로그인 토큰)"
    users ||--o{ worksheets : "1:N (학습지 업로드)"
    users |o--o{ worksheets : "1:N (마지막 저장자, last_saved_by NULL 허용)"
    users ||--o{ worksheet_generations : "1:N (AI 생성 요청)"
    users ||--o{ comments : "1:N (교사 코멘트 작성)"

    students |o--o{ worksheets : "1:N (학생별 학습지, student_id NULL 허용)"
    students ||--o| student_insights : "1:0..1 (최신 성공 인사이트)"
    users ||--o{ student_insights : "1:N (인사이트 생성 요청자)"

    worksheets ||--o{ worksheet_pages : "1:N (페이지 미리보기/OCR)"
    worksheets ||--o{ worksheet_settings : "1:N (영역별 첨삭 설정)"
    worksheets ||--o{ worksheet_generations : "1:N (AI 첨삭 생성 작업)"
    worksheets ||--o{ corrections : "1:N (AI 첨삭 항목)"
    worksheets ||--o{ comments : "1:N (교사 코멘트)"
    worksheets ||--o| worksheet_saved_results : "1:0..1 (마지막 명시적 저장본)"
    users ||--o{ worksheet_saved_results : "1:N (저장자)"
    worksheet_generations |o--o{ worksheet_saved_results : "1:N (저장 당시 생성 작업, NULL 허용)"

    worksheet_pages ||--o{ corrections : "1:N (페이지별 첨삭)"
    worksheet_pages ||--o{ comments : "1:N (페이지별 코멘트)"
    corrections |o--o{ comments : "1:N (보충 설명 대상, correction_id NULL 허용)"
    worksheet_generations ||--o{ corrections : "1:N (생성 작업 결과)"

    worksheet_generations ||--o{ worksheet_transcriptions : "1:N (생성 작업별 확정 전사문)"
    worksheet_pages ||--o{ worksheet_transcriptions : "1:N (페이지별 전사문)"
    worksheet_generations ||--o{ worksheet_generation_results : "1:N (생성 결과 아카이브)"
    worksheet_pages ||--o{ worksheet_generation_results : "1:N (페이지별 결과)"
    worksheet_transcriptions ||--o{ worksheet_generation_results : "1:N (결과가 기준으로 한 전사문)"
    worksheet_generations |o--o{ worksheet_generations : "1:N (재시도 원본, 논리 참조)"

    users ||--o{ qr_session : "1:N (QR 세션 생성자, 논리 참조)"
    worksheets |o--o{ qr_session : "1:N (파일 교체 대상, NULL 허용, 논리 참조)"
    qr_session |o--o{ refresh_tokens : "1:N (QR 로그인 토큰 표시, 논리 참조)"

    academies {
        BIGINT id PK
        VARCHAR name
        VARCHAR subscription_status
        DATETIME plan_expires_at
        BOOLEAN settings_initialized
        DATETIME created_at
        DATETIME updated_at
    }

    users {
        BIGINT id PK
        BIGINT academy_id FK
        VARCHAR email UK
        VARCHAR password_hash
        VARCHAR name
        VARCHAR role
        VARCHAR status
        VARCHAR phone_number
        DATE hire_date
        BIGINT invited_by FK
        DATETIME last_login_at
        DATETIME created_at
        DATETIME updated_at
    }

    user_invitations {
        BIGINT id PK
        BIGINT academy_id FK
        BIGINT invited_by FK
        VARCHAR name
        VARCHAR email
        CHAR token_hash UK
        VARCHAR status
        DATETIME expires_at
        DATETIME accepted_at
        DATETIME created_at
    }

    refresh_tokens {
        BIGINT id PK
        BIGINT user_id FK
        CHAR token_hash UK
        DATETIME expires_at
        VARCHAR qr_session_id "QR 로그인으로 발급된 토큰 표시, NULL 허용"
        DATETIME revoked_at
        DATETIME created_at
    }

    qr_session {
        BIGINT id PK
        VARCHAR session_id UK "UUID, 노트북 사용"
        VARCHAR qr_token UK "일회용, 휴대폰(QR) 사용"
        BIGINT user_id "생성자"
        BIGINT worksheet_id "파일 교체 대상, NULL 허용"
        ENUM status "PENDING / SCANNED / APPROVED / COMPLETED / REJECTED / EXPIRED"
        DATETIME expires_at
        DATETIME uploaded_at "QR 하나당 업로드 1회"
        DATETIME created_at
    }

    worksheets {
        BIGINT id PK
        BIGINT academy_id FK
        BIGINT user_id FK
        VARCHAR status "DRAFT / PROCESSING / READY / FAILED"
        VARCHAR title
        BIGINT student_id FK
        ENUM save_status "UNSAVED / TEMP_SAVED / COMPLETED"
        DATETIME first_saved_at
        DATETIME last_saved_at
        DATETIME completed_at
        BIGINT last_saved_by FK
        DATETIME deleted_at
        VARCHAR original_filename
        VARCHAR file_url
        VARCHAR file_type
        BIGINT file_size
        CHAR file_hash
        INT page_count
        INT version "If-Match 논의 대상"
        DATETIME created_at
        DATETIME updated_at
    }

    worksheet_saved_results {
        BIGINT worksheet_id PK, FK
        BIGINT revision "명시적 저장 횟수, 이력 아님"
        INT schema_version
        VARCHAR source_file_hash
        BIGINT source_generation_id FK
        BIGINT saved_by FK
        DATETIME saved_at
        JSON snapshot "검토 응답 및 삭제 행 포함 편집 상태"
        INT version "JPA 낙관적 락"
        DATETIME created_at
        DATETIME updated_at
    }

    student_insights {
        BIGINT student_id PK, FK
        VARCHAR input_hash "동일 입력 재사용 기준"
        VARCHAR model
        VARCHAR prompt_version
        INT schema_version
        VARCHAR status "READY / NO_FEEDBACK"
        JSON source_results "최대 10개 후보 메타데이터"
        JSON result "인사이트·수업 추천·실제 사용 근거"
        INT used_result_count
        DATE analysis_from
        DATE analysis_to
        DATETIME generated_at
        BIGINT generated_by FK
        INT version "JPA 낙관적 락"
        DATETIME created_at
        DATETIME updated_at
    }

    worksheet_pages {
        BIGINT id PK
        BIGINT worksheet_id FK
        INT page_number
        VARCHAR preview_image_url
        INT width
        INT height
        JSON ocr_result
        CHAR ocr_file_hash
        DATETIME created_at
    }

    worksheet_settings {
        BIGINT id PK
        BIGINT worksheet_id FK
        VARCHAR area "GRAMMAR_SPELLING 등 4종"
        VARCHAR level "STANDARD | ADVANCED"
        DATETIME created_at
        DATETIME updated_at
    }

    worksheet_generations {
        BIGINT id PK
        BIGINT worksheet_id FK
        BIGINT requested_by FK
        VARCHAR idempotency_key UK
        VARCHAR status
        VARCHAR current_stage
        VARCHAR client_mode "LEGACY_MOCK / FIXED / TERRA"
        JSON request_ai_profile "접수 당시 계약·프롬프트 프로필"
        CHAR request_file_hash
        JSON request_settings_snapshot
        BOOLEAN is_retryable
        VARCHAR error_code
        TEXT error_message
        INT retry_count
        BIGINT retry_of_generation_id "재시도 원본 작업, 논리 참조"
        BIGINT input_transcription_id "확정 전사문, 논리 참조"
        INT version "JPA 낙관적 락"
        DATETIME started_at
        DATETIME completed_at
        DATETIME created_at
        DATETIME updated_at
    }

    corrections {
        BIGINT id PK
        BIGINT worksheet_id FK
        BIGINT page_id FK
        BIGINT generation_id FK
        VARCHAR area "GRAMMAR_SPELLING 등 4종"
        TEXT original_text
        TEXT ai_initial_content
        TEXT content
        TEXT explanation
        JSON regions
        VARCHAR action "REPLACE / GUIDANCE"
        VARCHAR feedback_type "CORRECTION / SUGGESTION"
        JSON issue_kinds
        JSON anchor
        JSON v11_details "v1.1 카드 전체 원문 연결·동작"
        BOOLEAN location_uncertain
        JSON warnings
        BOOLEAN requires_review
        BOOLEAN is_edited
        BOOLEAN is_applied "첨삭 적용 여부, 기본 TRUE"
        VARCHAR status
        INT version "If-Match 논의 대상"
        DATETIME deleted_at
        DATETIME created_at
        DATETIME updated_at
    }

    worksheet_transcriptions {
        BIGINT id PK
        BIGINT generation_id FK
        BIGINT page_id FK
        INT page_number
        CHAR source_file_hash
        VARCHAR source_image_url
        CHAR source_image_hash
        INT image_width
        INT image_height
        VARCHAR model
        VARCHAR normalization_version
        LONGTEXT transcription_text
        CHAR text_hash
        DATETIME created_at
    }

    worksheet_generation_results {
        BIGINT id PK
        BIGINT generation_id FK
        BIGINT page_id FK
        BIGINT transcription_id FK
        VARCHAR status "VALIDATED / UNREADABLE"
        VARCHAR model
        VARCHAR contract_version
        VARCHAR prompt_version
        VARCHAR validation_version
        LONGTEXT raw_response
        JSON validation_result
        JSON correction_links
        TEXT parse_error
        DATETIME created_at
    }

    comments {
        BIGINT id PK
        BIGINT worksheet_id FK
        BIGINT page_id FK
        BIGINT user_id FK
        VARCHAR highlight_type
        VARCHAR color "RED / BLUE / YELLOW / GREEN"
        JSON regions
        TEXT content
        VARCHAR feedback_type "CORRECTION / SUGGESTION / GENERAL / SUPPLEMENT"
        VARCHAR area "대표 영역, 일반·보충 설명은 NULL"
        JSON issue_kinds "일반 오류 종류 배열"
        BIGINT correction_id FK
        INT version "If-Match 논의 대상"
        DATETIME deleted_at
        DATETIME created_at
        DATETIME updated_at
    }

    academy_grades {
        BIGINT id PK
        BIGINT academy_id FK
        VARCHAR name
        VARCHAR grade_group "ELEMENTARY / MIDDLE / CUSTOM"
        BOOLEAN enabled
        DATETIME created_at
        DATETIME updated_at
    }

    academy_classes {
        BIGINT id PK
        BIGINT academy_id FK
        VARCHAR name
        DATETIME created_at
        DATETIME updated_at
    }

    student_memos {
        BIGINT id PK
        BIGINT student_id FK
        BIGINT author_id FK
        VARCHAR content "최대 1000자"
        DATETIME created_at
        DATETIME updated_at "미수정/구 데이터 NULL 허용"
        DATETIME deleted_at
    }

    students {
        BIGINT id PK
        BIGINT academy_id FK
        VARCHAR name
        VARCHAR grade
        VARCHAR class_name
        BIGINT grade_id FK
        BIGINT class_id FK
        VARCHAR student_phone
        VARCHAR guardian_phone
        DATETIME deleted_at
        INT version "낙관적 락 버전"
        DATETIME created_at
        DATETIME updated_at
    }
```

---

## 2. 회원 및 인증 테이블 명세

### ① `academies` (학원 정보 및 유료 이용 상태)

> **역할**: 유료 서비스 구독 단위 및 소속 원장·선생님·학습지 데이터의 테넌트(조직) 격리
> 

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT UNSIGNED` | X | `AUTO_INCREMENT` | **PK** | 학원 고유 ID (`academyId`) |
| `name` | `VARCHAR(100)` | X | - | - | 학원명 |
| `subscription_status` | `VARCHAR(20)` | X | `'ACTIVE'` | `INDEX` | 유료 서비스 상태 (`ACTIVE`: 이용중, `EXPIRED`: 만료, `SUSPENDED`: 정지) |
| `plan_expires_at` | `DATETIME(3)` | O | `NULL` | - | 유료 이용권 만료 일시 |
| `settings_initialized` | `BOOLEAN` | X | `FALSE` | 애플리케이션 관리 | 기본 학년·기존 학생 학년/반의 일회성 연결 완료 여부 |
| `created_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | - | 등록 일시 |
| `updated_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | `ON UPDATE` | 수정 일시 |

---

### ② `users` (회원 — 원장 및 선생님)

> **역할**: 이메일을 ID로 사용하는 회원 테이블. 최고 관리자(원장)는 개발자가 직접 부여하고, 선생님은 원장의 초대 이메일을 통해 가입
> 

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT UNSIGNED` | X | `AUTO_INCREMENT` | **PK** | 회원 고유 ID (`userId`) |
| `academy_id` | `BIGINT UNSIGNED` | X | - | **FK** (`academies.id`), `INDEX` | 소속 학원 ID |
| `email` | `VARCHAR(255)` | X | - | **UNIQUE** (`UK_users_email`) | 로그인 ID로 사용하는 이메일 |
| `password_hash` | `VARCHAR(255)` | X | - | - | 암호화(BCrypt/Argon2)된 비밀번호 |
| `name` | `VARCHAR(50)` | X | - | - | 회원 이름 (원장/선생님 실명) |
| `role` | `VARCHAR(20)` | X | `'TEACHER'` | `CHECK (role IN ('DIRECTOR', 'TEACHER'))` | 권한 (`DIRECTOR`: 최고 관리자/원장 — 개발자가 직접 부여, `TEACHER`: 선생님) |
| `status` | `VARCHAR(20)` | X | `'ACTIVE'` | `INDEX` | 계정 상태 (`ACTIVE`: 활성, `INACTIVE`: 비활성/퇴사, `LOCKED`: 잠김) |
| `phone_number` | `VARCHAR(20)` | O | `NULL` | - | **v4 추가** — 회원 연락처. 선택 입력 |
| `hire_date` | `DATE` | O | `NULL` | - | **v4 추가** — 입사일. 선택 입력 |
| `invited_by` | `BIGINT UNSIGNED` | O | `NULL` | **FK** (`users.id`) | 초대한 원장의 `user_id` (개발자가 직접 생성한 원장 계정은 `NULL`) |
| `last_login_at` | `DATETIME(3)` | O | `NULL` | - | 마지막 로그인 일시 |
| `created_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | - | 가입 완료 일시 |
| `updated_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | `ON UPDATE` | 수정 일시 |

---

### ③ `user_invitations` (선생님 초대 이메일 관리)

> **역할**: 최고 관리자(원장)가 선생님에게 발송한 초대 이메일의 인증 토큰, 만료 시간, 가입 수락 여부를 관리
> 

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT UNSIGNED` | X | `AUTO_INCREMENT` | **PK** | 초대 고유 ID (`invitationId`) |
| `academy_id` | `BIGINT UNSIGNED` | X | - | **FK** (`academies.id`) | 초대하는 학원 ID |
| `invited_by` | `BIGINT UNSIGNED` | X | - | **FK** (`users.id`) | 초대를 발송한 최고 관리자(원장) ID |
| `name` | `VARCHAR(50)` | O | `NULL` | - | **v4 추가** — 초대받을 선생님 이름. 초대 시 입력한 경우만 저장 |
| `email` | `VARCHAR(255)` | X | - | `INDEX(email, status)` | 초대받을 선생님 이메일 |
| `token_hash` | `CHAR(64)` | X | - | **UNIQUE** (`UK_invitation_token`) | 초대 링크에 포함된 일회용 인증 토큰의 SHA-256 해시 |
| `status` | `VARCHAR(20)` | X | `'PENDING'` | `INDEX` | 초대 상태 (`PENDING`: 대기, `ACCEPTED`: 수락완료, `EXPIRED`: 만료, `REVOKED`: 취소) |
| `expires_at` | `DATETIME(3)` | X | - | - | 초대 링크 만료 일시 (예: 발송 후 48시간 또는 7일) |
| `accepted_at` | `DATETIME(3)` | O | `NULL` | - | 선생님이 링크를 통해 비밀번호 설정 및 가입을 완료한 시각 |
| `created_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | - | 초대 발송 일시 |

---

### ④ `refresh_tokens` (로그인 인증 토큰 관리)

> **역할**: 유료 서비스 비인가 접근 차단 및 로그아웃/계정 정지 시 즉시 토큰 무효화 처리
> 

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT UNSIGNED` | X | `AUTO_INCREMENT` | **PK** | 토큰 고유 ID |
| `user_id` | `BIGINT UNSIGNED` | X | - | **FK** (`users.id`), `INDEX` | 소유 회원 ID |
| `token_hash` | `CHAR(64)` | X | - | **UNIQUE** | 발급된 Refresh Token 해시값 |
| `expires_at` | `DATETIME(3)` | X | - | `INDEX` | 토큰 만료 일시 |
| `qr_session_id` | `VARCHAR(36)` | O | `NULL` | - | **v4 추가** — QR 로그인·연결로 발급된 토큰이 속한 QR 세션 ID(`qr_session.session_id`). 일반 로그인은 NULL. 재발급 시 새 토큰에도 유지하며, QR 업로드의 대상 검증에 사용. FK 없음 |
| `revoked_at` | `DATETIME(3)` | O | `NULL` | - | 로그아웃 또는 강제 만료 처리 일시 (`NULL`이면 유효) |
| `created_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | - | 발급 일시 |

---

### ④-1 `qr_session` (QR 로그인·사진 업로드 연계 세션)

> **관련 API**: `POST /auth/qr-sessions`, `/scan`, `/{sessionId}/approve`, `/{sessionId}/reject`, `/status`, `/token`, `/link` (API 명세 2.4). 노트북이 QR을 만들고 휴대폰이 스캔해 로그인하거나, 이미 로그인된 휴대폰이 연결해 학습지 사진을 올린다. [변경 SQL](../infra/db/2026-11-12_qr_login.sql)

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | X | `AUTO_INCREMENT` | **PK** | QR 세션 행 ID |
| `session_id` | `VARCHAR(36)` | X | - | **UNIQUE** (`uk_qr_session_session_id`) | UUID v4. 노트북이 상태 확인·승인·거절에 사용하며 QR에는 담지 않음 |
| `qr_token` | `VARCHAR(64)` | X | - | **UNIQUE** (`uk_qr_session_qr_token`) | 휴대폰(QR 링크)이 사용하는 일회용 토큰 |
| `user_id` | `BIGINT` | X | - | 애플리케이션 검증 | QR 세션 생성자. 승인·거절은 생성자만 가능. FK 없음 |
| `worksheet_id` | `BIGINT` | O | `NULL` | 애플리케이션 검증 | 지정하면 해당 학습지 파일 교체용, NULL이면 신규 업로드용. FK 없음 |
| `status` | `ENUM` | X | `PENDING` | 애플리케이션 상태 전이 검증 | `PENDING`, `SCANNED`, `APPROVED`, `COMPLETED`, `REJECTED`, `EXPIRED`. 허용 전이: PENDING→SCANNED→APPROVED→COMPLETED, PENDING/SCANNED→REJECTED, 종료 전 상태→EXPIRED, 로그인된 휴대폰 연결(link) 경로의 PENDING→COMPLETED |
| `expires_at` | `DATETIME(6)` | X | - | - | 만료 시각. 지난 활성 세션은 조회 시 `EXPIRED`로 처리 |
| `uploaded_at` | `DATETIME(6)` | O | `NULL` | - | QR로 사진을 올린 시각. 값이 있으면 이 QR로는 더 올릴 수 없음(QR 하나당 사진 한 번) |
| `created_at` | `DATETIME(6)` | X | - | JPA 감사 | 생성 시각 |

- `COMPLETED`는 QR 로그인 완료이며 사진 업로드나 첨삭 최종 저장 완료를 뜻하지 않는다.
- 로그인 토큰 발급 시 `refresh_tokens.qr_session_id`에 세션 ID를 남겨 이후 QR 업로드의 대상 검증에 사용한다. 운영 DB 적용은 `develop`을 `main`에 머지하기 전 수동으로 수행한다.

---

## 3. 학습지 및 AI 첨삭 테이블 명세

### ⑤ `worksheets` (학습지 마스터)

> **관련 API**: #1 업로드, #2 상세 조회, #3 파일 교체, #9 검토 화면 조회
> 

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT UNSIGNED` | X | `AUTO_INCREMENT` | **PK** | 학습지 고유 ID (`worksheetId`) |
| `academy_id` | `BIGINT UNSIGNED` | X | - | **FK** (`academies.id`), `INDEX` | 소속 학원 ID (학원 단위 학습지 접근 제어) |
| `user_id` | `BIGINT UNSIGNED` | X | - | **FK** (`users.id`), `INDEX` | 학습지를 최초 업로드한 회원(선생님/원장) ID. 마지막 저장자 `last_saved_by`와 구분 |
| `status` | `VARCHAR(30)` | X | `'DRAFT'` (엔티티 초기값) | `INDEX` | AI 처리 상태 (`DRAFT`: 생성 전, `PROCESSING`: 생성 중, `READY`: AI 처리 완료, `FAILED`: 실패). 업무 저장 상태 `save_status`와 구분. #3 파일 교체, #5 설정 변경은 `DRAFT`, `FAILED`에서만 허용 |
| `title` | `VARCHAR(255)` | O | `NULL` | - | **B1 추가** — 학습지 제목. 기존 자료와 최초 업로드는 미입력 허용 |
| `student_id` | `BIGINT` | O | `NULL` | **FK** (`students.id`, `fk_worksheets_student`), `INDEX` (`idx_worksheets_student_id`) | **B1 추가** — 연결 학생 ID. 기존 자료와 최초 업로드는 미지정 허용. 같은 기관 여부는 애플리케이션에서 검증 |
| `save_status` | `ENUM('COMPLETED','TEMP_SAVED','UNSAVED')` | X | `'UNSAVED'` | - | **B1 추가** — 업무 저장 상태 (`UNSAVED`: 미저장, `TEMP_SAVED`: 임시저장, `COMPLETED`: 최종 저장). 기존 AI 상태와 독립 |
| `first_saved_at` | `DATETIME(6)` | O | `NULL` | - | **B1 추가** — 최초 임시/최종 저장 시각을 보관하는 필드 |
| `last_saved_at` | `DATETIME(6)` | O | `NULL` | - | **B1 추가** — 가장 최근 명시적 저장 시각을 보관하는 필드 |
| `completed_at` | `DATETIME(6)` | O | `NULL` | - | **B1 추가** — 업무 최종 저장 완료 시각을 보관하는 필드. `worksheet_generations.completed_at`의 AI 작업 종료 시각과 구분 |
| `last_saved_by` | `BIGINT` | O | `NULL` | **FK** (`users.id`, `fk_worksheets_last_saved_by`), `INDEX` (`idx_worksheets_last_saved_by`) | **B1 추가** — 마지막 저장자. 기존 업로더 `user_id`는 유지 |
| `deleted_at` | `DATETIME(6)` | O | `NULL` | - | **B1 추가** — 학습지 논리 삭제 시각을 보관하는 필드 |
| `original_filename` | `VARCHAR(255)` | X | - | - | 업로드한 원본 파일명 |
| `file_url` | `VARCHAR(500)` | X | - | - | 스토리지(S3 등)에 저장된 원본 파일 경로 |
| `file_type` | `VARCHAR(10)` | X | - | `CHECK` | 파일 확장자/형식 (`JPG`, `JPEG`, `PNG`, `PDF`만 허용) |
| `file_size` | `BIGINT UNSIGNED` | X | - | - | 파일 크기 (Byte) |
| `file_hash` | `CHAR(64)` | X | - | - | 원본 파일 SHA-256 해시 (#8 재시도 시 파일 변경 여부 검증 및 OCR 재사용 판별용) |
| `page_count` | `INT UNSIGNED` | X | `1` | - | 총 페이지 수 (초기 MVP는 1장, 추후 다중 PNG/PDF 업로드 시 확장) |
| `version` | `INT UNSIGNED` | X | `1` | *(팀 논의 대상)* | `If-Match` 헤더(ETag) 검증용 낙관적 락 버전 (제거 합의 시 생략 가능) |
| `created_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | - | 생성 일시 |
| `updated_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | `ON UPDATE` | 수정 일시 |

- **B1 반영 범위**: 위 8개 컬럼과 학생·저장자 FK 및 인덱스를 추가했다. 기존 자료의 AI 상태·버전은 유지하며, `save_status`는 `UNSAVED`, 나머지 추가 컬럼은 `NULL`로 시작한다. 임시/최종 저장·삭제 API 및 삭제 데이터 자동 제외 처리는 이번 모델 추가에 포함되지 않는다.

---

### ⑥ `worksheet_pages` (학습지 페이지별 미리보기 및 OCR 캐시)

> **관련 API**: #1 업로드(미리보기 생성), #2 상세 조회, #3 파일 교체, #8 생성 재시도(OCR 재사용), #10·#15·#17(`pageId` 참조)
> 

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT UNSIGNED` | X | `AUTO_INCREMENT` | **PK** | 페이지 고유 ID (`pageId`) |
| `worksheet_id` | `BIGINT UNSIGNED` | X | - | **FK** (`worksheets.id`), `UK(worksheet_id, page_number)` | 소속 학습지 ID |
| `page_number` | `INT UNSIGNED` | X | - | `UK(worksheet_id, page_number)` | 페이지 번호 (1부터 시작, 다중 이미지/PDF 확장 대비) |
| `preview_image_url` | `VARCHAR(500)` | X | - | - | 페이지별 변환된 미리보기 이미지 URL |
| `width` | `INT UNSIGNED` | X | - | - | 미리보기 이미지 가로 크기(px) — 좌표 계산 기준 |
| `height` | `INT UNSIGNED` | X | - | - | 미리보기 이미지 세로 크기(px) — 좌표 계산 기준 |
| `ocr_result` | `JSON` | O | `NULL` | - | 페이지별 추출된 OCR 텍스트 및 바운딩 박스 데이터 |
| `ocr_file_hash` | `CHAR(64)` | O | `NULL` | - | OCR 수행 당시의 `worksheets.file_hash` (#8 재시도 시 현재 파일 해시와 일치하면 OCR 재사용) |
| `created_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | - | 생성 일시 |

---

### ⑦ `worksheet_settings` (학습지 첨삭 설정)

> **관련 API**: #4 첨삭 설정 조회, #5 첨삭 설정 저장 (`areas[{area, level}]`)
> 

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT UNSIGNED` | X | `AUTO_INCREMENT` | **PK** | 설정 고유 ID |
| `worksheet_id` | `BIGINT UNSIGNED` | X | - | **FK** (`worksheets.id`), `UK(worksheet_id, area)` | 소속 학습지 ID |
| `area` | `VARCHAR(50)` | X | - | `UK(worksheet_id, area)`, `CHECK` | 첨삭 영역 (4종):- `'GRAMMAR_SPELLING'` (문법 및 철자)- `'VOCABULARY_EXPRESSION'` (어휘 및 표현)- `'SENTENCE_STRUCTURE'` (문장 구성)- `'CONTENT_SUMMARY'` (내용 및 요약) |
| `level` | `VARCHAR(30)` | X | - | `CHECK (level IN ('STANDARD', 'ADVANCED'))` | AI 개입 수준 (2종):- `'STANDARD'` (스탠다드)- `'ADVANCED'` (어드밴스드) |
| `created_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | - | 생성 일시 |
| `updated_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | `ON UPDATE` | 수정 일시 |
- **테이블 조건**: #5 저장 시 기존 설정을 교체하며, 애플리케이션 트랜잭션에서 최소 1개 영역 이상(`COUNT >= 1`) 선택되었는지 검증합니다.

---

### ⑧ `worksheet_generations` (AI 첨삭 생성 작업 이력)

> **관련 API**: #6 생성 요청, #7 생성 상태 조회, #8 생성 재시도, #9 검토 화면 조회
> 

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT UNSIGNED` | X | `AUTO_INCREMENT` | **PK** | 생성 작업 고유 ID (`generationId`) |
| `worksheet_id` | `BIGINT UNSIGNED` | X | - | **FK** (`worksheets.id`), `INDEX(worksheet_id, created_at DESC)` | 소속 학습지 ID |
| `requested_by` | `BIGINT UNSIGNED` | X | - | **FK** (`users.id`), `INDEX` | AI 첨삭 생성을 요청한 회원 ID (유료 API 호출 이력 추적용) |
| `idempotency_key` | `VARCHAR(100)` | X | - | **UNIQUE** (`UK_generation_idempotency_key`) | `Idempotency-Key` 헤더 값 (중복 요청 방지) |
| `status` | `VARCHAR(30)` | X | `'PENDING'` | `INDEX` | 작업 상태 (`PENDING`: 대기, `RUNNING`: 실행, `SUCCEEDED`: 성공, `FAILED`: 실패) |
| `current_stage` | `VARCHAR(30)` | X | `'QUEUED'` | - | 처리 단계 (`QUEUED`, `OCR`, `AI_CORRECTION`, `COMPLETED`) |
| `client_mode` | `VARCHAR(30)` | O | `NULL` | enum 문자열 (`updatable=false`) | **v4 추가** — 접수 당시 실행 경로 (`LEGACY_MOCK`, `FIXED`, `TERRA`). NULL인 과거 작업은 새 워커가 자동 실행하지 않음 |
| `request_ai_profile` | `JSON` | O | `NULL` | `updatable=false` | **v4 추가** — 접수 당시 AI 계약 버전·프롬프트 후보·결과 메타데이터 프로필. 과거 요청은 불변 보존 |
| `request_file_hash` | `CHAR(64)` | X | - | - | 작업 요청 당시의 `worksheets.file_hash` (#8 재시도 시 파일 동일 여부 검증용) |
| `request_settings_snapshot` | `JSON` | X | - | - | 작업 요청 당시의 `areas[{area, level}]` 스냅샷 (#8 재시도 시 설정 동일 여부 검증용) |
| `is_retryable` | `BOOLEAN` | X | `FALSE` | - | 실패 시 재시도 가능 여부 (일시적 타임아웃/외부 API 오류 등은 `TRUE`) |
| `error_code` | `VARCHAR(50)` | O | `NULL` | - | 실패 시 오류 코드 |
| `error_message` | `TEXT` | O | `NULL` | - | 실패 시 상세 오류 내용 |
| `retry_count` | `INT UNSIGNED` | X | `0` | - | 재시도 횟수 |
| `retry_of_generation_id` | `BIGINT` | O | `NULL` | 애플리케이션 검증 | **v4 추가** — #8 재시도의 원본 생성 작업 ID. FK 없음 |
| `input_transcription_id` | `BIGINT` | O | `NULL` | 애플리케이션 검증 | **v4 추가** — OCR 단계에서 확정한 전사문(`worksheet_transcriptions.id`). JSON anchor와 같은 논리 참조이며 저장·재사용 시 학원/학습지/파일/PNG 연결을 확인. FK 없음 |
| `version` | `INT UNSIGNED` | X | `1` | JPA `@Version` | 생성 작업 동시 변경 감지용 낙관적 락 버전 |
| `started_at` | `DATETIME(3)` | O | `NULL` | - | 작업 실행 시작 시각 |
| `completed_at` | `DATETIME(3)` | O | `NULL` | - | 작업 종료(성공/실패) 시각 |
| `created_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | - | 요청 생성 시각 |
| `updated_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | `ON UPDATE` | 상태 변경 시각 |

---

### ⑨ `corrections` (AI 첨삭 항목)

> **관련 API**: #9 검토 화면 조회, #10 목록 조회, #11 상세 조회, #12 내용 수정, #13 삭제, #14 삭제 취소(복원)
> 

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT UNSIGNED` | X | `AUTO_INCREMENT` | **PK** | 첨삭 고유 ID (`correctionId`) |
| `worksheet_id` | `BIGINT UNSIGNED` | X | - | **FK** (`worksheets.id`), `INDEX(worksheet_id, status, page_id, area)` | 소속 학습지 ID (#10 복합 필터링 인덱스) |
| `page_id` | `BIGINT UNSIGNED` | X | - | **FK** (`worksheet_pages.id`) | 소속 페이지 ID (`pageId`) |
| `generation_id` | `BIGINT UNSIGNED` | X | - | **FK** (`worksheet_generations.id`) | 이 첨삭을 생성한 작업 ID |
| `area` | `VARCHAR(50)` | X | - | `CHECK` | 첨삭 영역 (4종: `'GRAMMAR_SPELLING'`, `'VOCABULARY_EXPRESSION'`, `'SENTENCE_STRUCTURE'`, `'CONTENT_SUMMARY'`) — #10 필터링 대상, #12 수정 시 변경 불가 |
| `original_text` | `TEXT` | X | - | - | 인식된 원문 텍스트 (#12 수정 시 변경 불가) |
| `ai_initial_content` | `TEXT` | X | - | - | AI가 최초 제안한 수정문/제안문 원형 보존 |
| `content` | `TEXT` | X | - | - | 현재 수정문 또는 제안문 (#12 PATCH로 편집 가능, 삭제/복원 시에도 편집본 유지) |
| `explanation` | `TEXT` | X | - | - | 교사용 설명 (#12 수정 시 변경 불가) |
| `regions` | `JSON` | X | - | - | 페이지 내 위치/좌표 배열 (예: `[{"x": 10, "y": 20, "width": 100, "height": 30}]`) |
| `is_edited` | `BOOLEAN` | X | `FALSE` | - | 교사 편집 여부 (`TRUE`일 때 프론트에서 “설명이 AI 최초 제안 기준임” 표시 — #12 조건) |
| `is_applied` | `BOOLEAN` | X | `TRUE` | - | **v4 추가** — 교사가 해당 첨삭을 적용한 상태인지 여부. 삭제 상태 `status`와 독립 |
| `v11_details` | `JSON` | O | `NULL` | 애플리케이션 검증 (연속된 같은 전사 줄) | **v4 추가** — v1.1 카드의 전체 원문 연결(`anchors[]`), 수정 범위(`revisionScope`), 최초·현재 동작(`aiInitialEdit`, `edit`), 서버 검증 경고(`warnings`). 단일 `anchor`로 축약하지 않음. v1 카드는 NULL |
| `status` | `VARCHAR(20)` | X | `'ACTIVE'` | - | 삭제 상태 (`ACTIVE`: 활성, `DELETED`: 삭제됨) — #10 기본값 `ACTIVE`, #13·#14 상태 전환 |
| `version` | `INT UNSIGNED` | X | `1` | *(팀 논의 대상)* | `If-Match` 헤더 검증용 버전 (제거 합의 시 생략 가능) |
| `deleted_at` | `DATETIME(3)` | O | `NULL` | - | 삭제 일시 (`ACTIVE` 복원 시 `NULL` 처리) |
| `created_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | - | 생성 일시 |
| `updated_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | `ON UPDATE` | 수정 일시 |
| `action` | `VARCHAR(20)` | O | - | `CHECK (action IN ('REPLACE', 'GUIDANCE'))` | **v3 추가**(v4에서 NULL 허용으로 정정 — v1.1 카드는 `v11_details` 사용) — 제안 동작 (`REPLACE`: 원문 교체 제안, `GUIDANCE`: 내용 보완 안내). `GUIDANCE`는 `area='CONTENT_SUMMARY'`일 때만 허용하며, 기존 `ai_initial_content`·`content`에 보완 안내를 저장하고 원문 교체에 사용하지 않음. `REVIEW`는 이 테이블에 저장하지 않음 |
| `feedback_type` | `VARCHAR(20)` | O | - | `CHECK (feedback_type IN ('CORRECTION', 'SUGGESTION'))` | **v3 추가** — 첨삭 유형 (`CORRECTION`: 명확한 오류 수정 또는 필수 보완 안내, `SUGGESTION`: 선택적 개선 제안). 문제 종류 및 삭제 상태와 구분하며 #12 수정 시 변경 불가 |
| `issue_kinds` | `JSON` | O | - | 애플리케이션 검증 (허용값·최소 1개·중복 없음) | **v3 추가** — 문제 종류 배열 (`grammar`, `spelling`, `punctuation`, `vocabulary`, `sentence_structure`, `content`). 한 카드에 여러 종류를 담되 대표 영역은 기존 `area` 하나만 사용하며 꺼진 영역의 수정을 우회해서 포함하지 않음 |
| `anchor` | `JSON` | O | - | 애플리케이션 검증 (불변 전사 버전·원문 일치) | **v3 추가** — `transcription_id`, `line_id`, `occurrence`, `start`, `end`를 보존. 원문은 기존 `original_text`를 사용하며 한 전사 줄 안의 정확한 부분문자열만 허용. 줄·등장 순서는 1부터, 문자 위치는 줄 내부 UTF-16 기준 0부터·end 미포함. 전사 식별자는 JSON 내 논리 참조이며 전사 저장 구조는 후속 설계, DB FK를 의미하지 않음 |
| `location_uncertain` | `BOOLEAN` | O | - | - | **v3 추가** — 모델이 기준 PNG에서 원문 위치를 불확실하게 판단했는지 보존. 서버 검증 결과인 `requires_review` 및 교사 수정 여부인 `is_edited`와 구분 |
| `warnings` | `JSON` | O | - | 애플리케이션 검증 (배열, 경고가 없으면 `[]`) | **v3 추가** — 좌표 누락·잘못된 박스 제외·원문 범위 겹침 등 서버 검증 경고를 보존. 원문 anchor 불일치 등 정상 카드로 사용할 수 없는 후보는 별도 확인 데이터로 보존하며 이 테이블에 억지로 저장하지 않음 |
| `requires_review` | `BOOLEAN` | O | `NULL` | 애플리케이션 검증 (`warnings`·위치 불확실성 반영) | **v3 추가** — 이 카드에 서버 검증 경고 또는 모델의 위치 불확실성에 따른 추가 확인이 필요한지 표시. `FALSE`는 AI 첨삭·좌표가 정답이라는 뜻이 아니며 모든 카드는 교사 검토 대상 |

---

### ⑩ `comments` (교사 코멘트 및 강조 영역)

> **관련 API**: #9 검토 화면 조회, #15 목록 조회, #16 상세 조회, #17 작성, #18 수정, #19 삭제
> 

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT UNSIGNED` | X | `AUTO_INCREMENT` | **PK** | 코멘트 고유 ID (`commentId`) |
| `worksheet_id` | `BIGINT UNSIGNED` | X | - | **FK** (`worksheets.id`), `INDEX(worksheet_id, page_id, deleted_at)` | 소속 학습지 ID |
| `page_id` | `BIGINT UNSIGNED` | X | - | **FK** (`worksheet_pages.id`) | 소속 페이지 ID (`pageId` 필터링 대상) |
| `user_id` | `BIGINT UNSIGNED` | X | - | **FK** (`users.id`), `INDEX` | 코멘트를 작성한 회원(교사/원장) ID |
| `highlight_type` | `VARCHAR(20)` | X | - | `CHECK (highlight_type IN ('HIGHLIGHT', 'UNDERLINE'))` | 강조 방식 (`HIGHLIGHT`: 형광펜, `UNDERLINE`: 밑줄) — #18 수정 시 변경 불가 |
| `color` | `VARCHAR(20)` | X | `'BLUE'` (API) | enum 문자열 | **v4 추가** — 표시 색상 (`RED`, `BLUE`, `YELLOW`, `GREEN`). 생성 시 생략하면 `BLUE`, 수정 시 생략하면 기존 색상 유지. 운영 DB에 컬럼이 없으면 변경 SQL 필요 |
| `regions` | `JSON` | X | - | - | 선택한 원문 강조 영역 좌표 배열 (`regions`) — #18 수정 시 변경 불가 |
| `content` | `TEXT` | X | - | `CHECK (CHAR_LENGTH(TRIM(content)) > 0)` | 코멘트 내용 (#17 공백만 있는 문자열 저장 불가 조건 반영) |
| `feedback_type` | `VARCHAR(20)` | X | `GENERAL` | 애플리케이션 분류 검증 | **B8 추가** — 새 오류 `CORRECTION`, 개선 제안 `SUGGESTION`, 일반 코멘트 `GENERAL`, 기존 첨삭 보충 설명 `SUPPLEMENT`. 기존 코멘트는 GENERAL 유지 |
| `area` | `VARCHAR(50)` | O | `NULL` | 애플리케이션 검증 | **B8 추가** — 오류·제안의 대표 영역 1개. 일반·보충 설명에는 지정 불가. 문법의 과거 별칭은 표준값으로 정규화 |
| `issue_kinds` | `JSON` | O | `NULL` | 애플리케이션 검증 | **B8 추가** — 오류·제안은 중복·null 없는 일반 종류 배열 필수. 대표 영역과 대응하는 종류 최소 1개 필요. 일반·보충 설명의 공개 응답은 `[]`; 기존 DB NULL 허용 |
| `correction_id` | `BIGINT` | O | `NULL` | **FK** (`corrections.id`, `fk_comments_correction`), `INDEX` (`idx_comments_correction`) | **B8 추가** — SUPPLEMENT만 같은 학습지의 활성 카드 연결 필수. 존재·소속·활성은 서비스, 물리 참조는 변경 SQL의 FK로 검증. 오류 수 중복 증가 방지 |
| `version` | `INT UNSIGNED` | X | `1` | *(팀 논의 대상)* | `If-Match` 헤더 검증용 버전 (제거 합의 시 생략 가능) |
| `deleted_at` | `DATETIME(3)` | O | `NULL` | - | 삭제 일시 (`NULL`이면 활성, 값이 있으면 삭제됨 — #15 목록 제외 및 #16 조회 시 404 반환) |
| `created_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | - | 작성 일시 |
| `updated_at` | `DATETIME(3)` | X | `CURRENT_TIMESTAMP(3)` | `ON UPDATE` | 수정 일시 |

---

## 4. 학생 테이블 명세

### ⑪ `students` (학생 기본 정보)

> **역할**: 기관별 학생의 이름·학년·반·연락처를 보관하고 학습지와 연결하는 공통 모델. B1에서 엔티티·기관 범위 조회 저장소·변경 SQL을 추가했다.
>

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | X | `AUTO_INCREMENT` | **PK** | 학생 고유 ID (`studentId`) |
| `academy_id` | `BIGINT` | X | - | **FK** (`academies.id`, `fk_students_academy`), `INDEX(academy_id, name, id)` (`idx_students_academy_name_id`) | 소속 학원 ID. 기관 범위 조회에 사용 |
| `name` | `VARCHAR(50)` | X | - | 애플리케이션 검증 (공백만 입력 불가·앞뒤 공백 제거·최대 50자) | 학생 이름. 이름 자체에 UNIQUE 제약 없음 |
| `grade` | `VARCHAR(50)` | X | - | 애플리케이션 검증 (공백만 입력 불가·앞뒤 공백 제거·최대 50자) | 기존 데이터 이관/호환용 표시값. 현재 API의 학년은 grade_id의 설정 이름으로 표시 |
| `class_name` | `VARCHAR(100)` | O | `NULL` | 애플리케이션 검증 (최대 100자) | 기존 데이터 이관/호환용 표시값. 현재 API는 class_id로 반을 선택하고 현재 설정 이름으로 표시 |
| `grade_id` | `BIGINT` | O | `NULL` | **FK** (`academy_grades.id`, `fk_students_grade`), `INDEX` (`idx_students_grade_id`) | 학원 설정의 학년. 기존 데이터 이관 전 NULL 허용, 신규 API 등록은 필수 |
| `class_id` | `BIGINT` | O | `NULL` | **FK** (`academy_classes.id`, `fk_students_class`), `INDEX` (`idx_students_class_id`) | 학원 설정의 반. 미배정은 NULL, 학생이 배정된 반 삭제 차단 |
| `student_phone` | `VARCHAR(20)` | O | `NULL` | 애플리케이션 검증 (최대 20자) | 학생 연락처. 선택 입력. 현재 모델은 길이만 검증 |
| `guardian_phone` | `VARCHAR(20)` | O | `NULL` | 애플리케이션 검증 (최대 20자) | 보호자 연락처. 선택 입력. 현재 모델은 길이만 검증 |
| `deleted_at` | `DATETIME(6)` | O | `NULL` | 애플리케이션 기록 | 원장 전용 학생 삭제 시각. 활성 조회 제외, 반 FK 해제, 기존 작업 이력 보존 |
| `version` | `INT` | X | `0` | JPA `@Version` | 동시 수정 충돌을 감지하는 낙관적 락 버전 |
| `created_at` | `DATETIME(6)` | X | - | JPA 감사 (`@CreatedDate`) | 학생 최초 등록 시각. DB 기본값 없이 애플리케이션에서 기록 |
| `updated_at` | `DATETIME(6)` | X | - | JPA 감사 (`@LastModifiedDate`) | 학생 정보 수정 시각. DB `ON UPDATE` 없이 애플리케이션에서 기록 |

- **테이블 조건**: 학원당 여러 학생이 소속되며, 학생당 여러 학습지를 연결할 수 있다. 학생과 학습지의 기관 일치는 단순 FK가 아닌 애플리케이션 검증으로 보장한다. 학생·학습지에 추가한 FK에는 `ON DELETE CASCADE`를 지정하지 않는다.

- 학생 삭제 시 class_id만 해제하고 class_name에는 삭제 직전 표시 이름을 보존한다. 학생·메모·학습지·인사이트 행과 첨삭 snapshot은 물리 삭제하지 않는다.

---

## 5. 마지막 저장본·학생 인사이트·학원 설정 테이블 명세

### ⑫ `worksheet_saved_results` (학습지별 마지막 명시적 저장본)

> **관련 API**: `POST /worksheets/{worksheetId}/save-draft`, `POST /worksheets/{worksheetId}/complete`, `GET /worksheets/{worksheetId}/saved-result`, `POST /worksheets/{worksheetId}/resume` — B5–B7 구현. 쓰기는 READY·업로더 본인 기준이며, B7에서 저장본 조회는 임시저장 본인만·완료는 같은 기관 원장/선생님에게 공유한다. 완료 후 현재 ETag를 사용한 본인의 완료 재요청은 허용하고 임시저장·이어쓰기는 거부한다. 삭제 학습지는 제외한다.
>

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `worksheet_id` | `BIGINT` | X | - | **PK**, **FK** (`worksheets.id`, `fk_saved_results_worksheet`) | 학습지별 최신 저장본 한 개. 첫 임시저장 또는 직접 최종 저장에서 생성 |
| `revision` | `BIGINT` | X | - | 애플리케이션 관리 | 첫 저장 1, 임시저장·최초 최종 저장마다 1 증가. 완료 재요청은 유지. 과거 저장본 이력은 보관하지 않음 |
| `schema_version` | `INT` | X | `1` (기존 SQL) | 애플리케이션 관리 | JSON 저장 구조 버전. B8부터 새 저장은 2, 기존 1도 읽기·복원 지원. v1에 없는 코멘트 분류는 GENERAL로 처리 |
| `source_file_hash` | `VARCHAR(64)` | X | - | 애플리케이션 검증 | 저장 당시 원본 파일 해시. 현재 원본과 다르면 조회·복원 거부 |
| `source_generation_id` | `BIGINT` | O | `NULL` | **FK** (`worksheet_generations.id`, `fk_saved_results_generation`), `INDEX` (`idx_saved_results_generation`) | 저장 당시 최신 AI 작업. B5 기존 READY 자료 호환을 위해 NULL 허용. B6 최종 저장은 현재 파일에 대한 최신 SUCCEEDED 작업 필수 |
| `saved_by` | `BIGINT` | X | - | **FK** (`users.id`, `fk_saved_results_user`), `INDEX` (`idx_saved_results_saved_by`) | 명시적으로 저장한 업로더. 원래 `worksheets.user_id`는 유지 |
| `saved_at` | `DATETIME(6)` | X | - | 애플리케이션 기록 | 마지막 명시적 저장 시각. 이어쓰기·개별 편집·저장본 조회로 갱신하지 않음 |
| `snapshot` | `JSON` | X | - | 애플리케이션 직렬화·버전 검증 | 저장 당시 전체 검토 응답과 모든 첨삭·코멘트의 복원용 편집 값. 삭제 행도 포함. B8 v2에는 코멘트 classification 포함. 작업본 변경과 분리하며 성장 집계도 최종 공개 review 사용 |
| `version` | `INT` | X | `0` (SQL) | JPA `@Version` | 저장본 행의 동시 변경 감지. `revision`과 별개 |
| `created_at` | `DATETIME(6)` | X | - | JPA 감사 (`@CreatedDate`) | 저장본 행 최초 생성 시각 |
| `updated_at` | `DATETIME(6)` | X | - | JPA 감사 (`@LastModifiedDate`) | 최신 저장본 교체 시각 |

- **테이블 조건**: 기존 학습지는 자동으로 저장본을 만들지 않는다. 저장 시 부모 학습지 행을 잠근 뒤 업무 저장 상태·시각과 JSON을 같은 트랜잭션에서 반영한다. 개별 첨삭·코멘트 쓰기도 같은 잠금을 사용한다.
- **복원 조건**: TEMP_SAVED에서 현재 학습지 ETag가 일치할 때만 저장 이후의 편집을 되돌린다. 저장 후 추가한 코멘트·첨삭은 논리 삭제하며 원본 AI 데이터·식별자·작성자·최초 작성 시각·기존 버전을 덮어쓰지 않는다. JPA가 변경된 버전을 증가시킨다. 완료 저장본은 읽기 전용이다.
- **보존 조건**: FK에 `ON DELETE CASCADE`를 지정하지 않는다. B6 최종 저장은 이 테이블의 기존 snapshot 구조를 재사용한다. 저장본 버전 이력·별도 최종 저장 테이블·리포트용 테이블은 추가하지 않았다.

---

### ⑬ `student_insights` (학생별 최신 수동 인사이트)

> **관련 API**: `GET /students/{studentId}/insights`, `POST /students/{studentId}/insights/generations`. 같은 기관 원장·선생님이 조회·수동 생성한다. 실패한 생성은 이전 성공 결과를 덮어쓰지 않는다. 자동 생성·작업 큐·과거 인사이트 이력은 없다.

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `student_id` | `BIGINT` | X | - | **PK**, **FK** (`students.id`, `fk_student_insights_student`) | 학생당 최신 성공 결과 하나. JPA @MapsId |
| `input_hash` | `VARCHAR(64)` | X | - | 애플리케이션 SHA-256 | 학생·기관·후보 ID/revision/원본/완료일·분석 정책·프롬프트·모델·출력 한도의 식별값 |
| `model` | `VARCHAR(100)` | X | - | 애플리케이션 설정 | 결과 생성에 사용한 모델. 피드백 없음은 AI 호출 없이 같은 캐시 메타데이터 기록 |
| `prompt_version` | `VARCHAR(60)` | X | - | 애플리케이션 관리 | 현재 AUTEDI-INSIGHT-PROMPT-v1 |
| `schema_version` | `INT` | X | - | 애플리케이션 관리 | 인사이트 JSON 버전. 현재 1 |
| `status` | `VARCHAR(20)` | X | - | 애플리케이션 검증 | READY 또는 NO_FEEDBACK 성공 결과만 저장. 실패·처리 중 상태는 저장하지 않음 |
| `source_results` | `JSON` | X | - | 최대 10개 후보 메타데이터 | 입력 식별·출처 확인용 후보 ID/revision/schemaVersion/원본 해시/생성 ID/완료일. 손상 제외 후 사용 건수와는 별개 |
| `result` | `JSON` | X | - | 응답·근거 검증 | insights 최대 3개, coachingPoints 최대 2개, 실제 사용한 발췌 근거. 원본 이미지·전체 스냅샷·학생 연락처는 저장하지 않음 |
| `used_result_count` | `INT` | X | - | 애플리케이션 관리 | 손상 저장본 제외 후 실제 분석한 완료본 수 |
| `analysis_from` | `DATE` | X | - | KST | 분석 요청 당시 최근 3개월 시작일 |
| `analysis_to` | `DATE` | X | - | KST | 분석 요청 당시 오늘 |
| `generated_at` | `DATETIME(6)` | X | - | 애플리케이션 기록 | 결과 생성 시각. 동일 입력 재사용·GET에서는 유지 |
| `generated_by` | `BIGINT` | X | - | **FK** (`users.id`, `fk_student_insights_user`), `INDEX` (`idx_student_insights_generated_by`) | 수동 생성·업데이트를 요청한 같은 기관 회원 |
| `version` | `INT` | X | `0` (SQL) | JPA @Version | 결과 행 낙관적 락 |
| `created_at` | `DATETIME(6)` | X | - | JPA 감사 | 첫 결과 생성 시각 |
| `updated_at` | `DATETIME(6)` | X | - | JPA 감사 | 최근 성공 결과 교체 시각 |

- 생성·AI 호출은 DB 트랜잭션 밖에서 실행한다. 저장 시 학생 행을 잠그고 최신 후보 식별값을 재검사하며, 분석 중 입력이 바뀌면 409로 새 결과 저장을 거부한다.
- 기존 학생·학습지·첨삭·저장본 컬럼은 변경하지 않는다. FK에 물리 삭제 cascade는 추가하지 않는다. [DB 변경 SQL](../infra/db/2026-11-28_student_insights.sql)은 운영 DB에 아직 적용하지 않았다.

---

### ⑭ `academy_grades` (학원별 학년 선택지)

> **역할**: 학원별 기본·추가 학년 및 사용 여부 관리. 기본 초1~초6·중1~중3은 새 학원에서 사용 해제 상태, 추가 학년은 생성 즉시 사용한다.

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | X | `AUTO_INCREMENT` | **PK** | 학년 선택 ID (`gradeId`) |
| `academy_id` | `BIGINT` | X | - | **FK** (`academies.id`, `fk_academy_grades_academy`) | 소속 학원 |
| `name` | `VARCHAR(50)` | X | - | **UNIQUE** (`academy_id, name`, `uk_academy_grades_name`) | 공백 제거 후 1~50자. 기존 학년 이름도 보존 |
| `grade_group` | `VARCHAR(20)` | X | - | enum 문자열 | `ELEMENTARY` / `MIDDLE` / `CUSTOM` |
| `enabled` | `BOOLEAN` | X | - | 애플리케이션 지정 | 신규 학생 배정 허용 여부. 해제해도 기존 학생 배정 유지 |
| `created_at` | `DATETIME(6)` | X | - | JPA 감사 | 생성 시각 |
| `updated_at` | `DATETIME(6)` | X | - | JPA 감사 | 변경 시각 |

---

### ⑮ `academy_classes` (학원별 반 목록)

> **역할**: 원장이 관리하는 반 선택지. 학생은 반 ID로 연결하며 반 이름 변경 시 현재 학생 정보에 반영한다.

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | X | `AUTO_INCREMENT` | **PK** | 반 선택 ID (`classId`) |
| `academy_id` | `BIGINT` | X | - | **FK** (`academies.id`, `fk_academy_classes_academy`) | 소속 학원 |
| `name` | `VARCHAR(100)` | X | - | **UNIQUE** (`academy_id, name`, `uk_academy_classes_name`) | 공백 제거 후 1~100자 |
| `created_at` | `DATETIME(6)` | X | - | JPA 감사 | 생성 시각 |
| `updated_at` | `DATETIME(6)` | X | - | JPA 감사 | 변경 시각 |

- 원장만 설정 변경, 같은 학원 원장·선생님이 선택지를 조회한다. 학생의 학년·반과 소속 기관의 일치는 애플리케이션에서 검증한다.
- 학원 행 잠금으로 학생 배정·학년 사용 변경·반 생성/수정/삭제를 직렬화한다. 배정 학생이 있는 반은 409로 삭제를 차단한다.
- 서버 시작 및 최초 접근에서 `settings_initialized=false`인 학원만 초기화한다. 기본 학년 생성 후 기존 학년·반의 서로 다른 이름을 등록하고 학생의 ID를 연결한다. 원래 문자열·학생 번호·연락처·첨삭 snapshot은 보존하며, 임의의 학년 이름 통합은 하지 않는다.
- 신규 구조는 `infra/db/2026-11-28_academy_settings.sql`과 일치한다. FK에 물리 삭제 cascade를 추가하지 않는다.

---

### ⑯ `student_memos` (기존 학생 메모 테이블 명세 보완)

> **역할**: 학생에게 남긴 메모·작성자·최초 작성 시각을 보존한다. 테이블은 기존 A4 구현이며 이번에는 updated_at/deleted_at 두 컬럼만 추가했다.

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | X | `AUTO_INCREMENT` | **PK** | 메모 ID |
| `student_id` | `BIGINT` | X | - | **FK** (`students.id`, `fk_student_memos_student`), `INDEX(student_id, created_at, id)` (`idx_student_memos_student_created`) | 메모 대상 학생 |
| `author_id` | `BIGINT` | X | - | **FK** (`users.id`, `fk_student_memos_author`) | 최초 작성자. 수정으로 변경하지 않음 |
| `content` | `VARCHAR(1000)` | X | - | 애플리케이션 검증 | 앞뒤 공백 제거 후 1~1000자 |
| `created_at` | `DATETIME(6)` | X | - | JPA 감사 | 최초 작성 시각. 수정으로 변경하지 않음 |
| `updated_at` | `DATETIME(6)` | O | `NULL` | 애플리케이션 기록 | 수정/삭제 시각. NULL이면 API는 created_at을 대체값으로 반환 |
| `deleted_at` | `DATETIME(6)` | O | `NULL` | 애플리케이션 기록 | 삭제 시각. 목록/개수에서 제외 |

- 작성자만 내용 수정, 작성자 또는 같은 학원 원장만 삭제 가능하다. 학생 삭제 시 메모 행은 보존하되 학생 경로 접근을 404로 차단한다.
- 별도 수정 이력·복원 테이블은 추가하지 않는다. 변경 SQL은 `infra/db/2026-11-29_student_memo_mutations.sql`이며 기존 행에 DML을 수행하지 않는다.

---

## 6. AI 생성 계약 v1.1 테이블 명세 (v4 추가)

### ⑰ `worksheet_transcriptions` (확정 전사문)

> **역할**: 페이지의 가변 OCR 캐시(`worksheet_pages.ocr_result`)와 별도로 생성 작업마다 확정한 전사문을 보존한다. 첨삭 anchor의 `transcription_id`가 가리키는 대상이며 갱신 메서드를 제공하지 않는 불변 행(`@Immutable`)이다.

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | X | `AUTO_INCREMENT` | **PK** | 전사문 ID (`transcriptionId`) |
| `generation_id` | `BIGINT` | X | - | **FK** (`worksheet_generations.id`), `UK(generation_id, page_id)` | 전사문을 확정한 생성 작업 |
| `page_id` | `BIGINT` | X | - | **FK** (`worksheet_pages.id`), `UK(generation_id, page_id)` | 대상 페이지 |
| `page_number` | `INT` | X | - | - | 확정 당시 페이지 번호 |
| `source_file_hash` | `VARCHAR(64)` | X | - | - | 확정 당시 원본 파일 해시(`request_file_hash`) |
| `source_image_url` | `VARCHAR(500)` | X | - | - | 기준 PNG의 저장 URL. 파일 교체 후에도 같은 이미지를 가리키도록 UUID 저장 URL 고정 |
| `source_image_hash` | `VARCHAR(64)` | X | - | - | 기준 PNG 해시 |
| `image_width` | `INT` | X | - | - | 기준 PNG 가로(px) |
| `image_height` | `INT` | X | - | - | 기준 PNG 세로(px) |
| `model` | `VARCHAR(100)` | X | - | - | 전사에 사용한 모델 |
| `normalization_version` | `VARCHAR(100)` | X | - | - | 전사 정규화 규칙 버전 (현재 `LF-PRESERVE-v1`) |
| `transcription_text` | `LONGTEXT` | X | - | - | 줄바꿈(`\n`)으로 이어 붙인 전사 원문. 줄 번호는 1부터 |
| `text_hash` | `VARCHAR(64)` | X | - | - | 전사 원문 SHA-256 |
| `created_at` | `DATETIME(6)` | X | - | JPA 감사 | 확정 시각 |

---

### ⑱ `worksheet_generation_results` (생성 결과 불변 아카이브)

> **역할**: AI의 최초 원문 응답과 서버 검증 결과를 페이지 단위로 보존한다. 정상 카드로 쓸 수 없는 확인·제외 후보도 `validation_result`에 남기며, 정상 카드와의 연결은 `correction_links`로 기록한다. `@Immutable`이다.

| 필드명 | 데이터 타입 | NULL 허용 | 기본값 | 제약 조건 / 인덱스 | 설명 및 비즈니스 조건 |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | X | `AUTO_INCREMENT` | **PK** | 결과 ID |
| `generation_id` | `BIGINT` | X | - | **FK** (`worksheet_generations.id`), `UK(generation_id, page_id)` | 소속 생성 작업 |
| `page_id` | `BIGINT` | X | - | **FK** (`worksheet_pages.id`), `UK(generation_id, page_id)` | 대상 페이지 |
| `transcription_id` | `BIGINT` | X | - | **FK** (`worksheet_transcriptions.id`) | 이 결과가 기준으로 삼은 전사문 |
| `status` | `VARCHAR(20)` | X | - | `CHECK` (`CHK_generation_result_status`) | `VALIDATED`: 해석·검증 성공, `UNREADABLE`: 응답 해석 실패 |
| `model` | `VARCHAR(100)` | X | - | - | 첨삭 생성 모델 |
| `contract_version` | `VARCHAR(100)` | X | - | - | AI 응답 계약 버전 (v1 / v1.1) |
| `prompt_version` | `VARCHAR(100)` | X | - | - | 프롬프트 버전 |
| `validation_version` | `VARCHAR(100)` | X | - | - | 서버 검증 규칙 버전 |
| `raw_response` | `LONGTEXT` | X | - | - | AI 원문 응답 그대로 보존 |
| `validation_result` | `JSON` | O | `NULL` | `CHECK` | 검증 결과(정상·확인 필요·제외 후보 전체). `VALIDATED`일 때만 값이 있고 `UNREADABLE`이면 NULL |
| `correction_links` | `JSON` | X | - | - | 결과와 저장된 `corrections` 카드의 연결 목록. `UNREADABLE`이면 빈 배열 |
| `parse_error` | `TEXT` | O | `NULL` | `CHECK` | 해석 실패 사유. `UNREADABLE`일 때만 값이 있음 |
| `created_at` | `DATETIME(6)` | X | - | JPA 감사 | 저장 시각 |

- `status`, `validation_result`, `parse_error`는 `VALIDATED`이면 검증 결과만, `UNREADABLE`이면 해석 실패 사유만 갖도록 CHECK로 묶여 있다.
- 두 테이블 모두 별도 변경 SQL이 `infra/db`에 없고 JPA 엔티티 정의 기준으로 작성했다. 운영 DB 적용 여부는 배포 담당자가 확인해야 한다.

---

## 7. v3 대비 v4 변경 사항

- **신규 테이블 3개**: ④-1 `qr_session`, ⑰ `worksheet_transcriptions`, ⑱ `worksheet_generation_results`.
- **`users`**: `phone_number`, `hire_date` 추가.
- **`user_invitations`**: `name` 추가.
- **`refresh_tokens`**: `qr_session_id` 추가(QR 로그인 토큰 표시).
- **`worksheet_generations`**: `client_mode`, `request_ai_profile`, `retry_of_generation_id`, `input_transcription_id` 추가. `version`은 JPA `@Version`으로 정정, 멱등키 UNIQUE 이름을 `UK_generation_idempotency_key`로 정정.
- **`corrections`**: `v11_details`, `is_applied` 추가. v3에서 NOT NULL로 적었던 `action`, `feedback_type`, `issue_kinds`, `anchor`, `location_uncertain`, `warnings`, `requires_review`는 엔티티 기준으로 NULL 허용으로 정정(v1.1 카드는 `v11_details`에 상세 보존).
- **`comments`**: `color` 추가.
- 신규 FK 없는 논리 참조(`qr_session.user_id`·`worksheet_id`, `refresh_tokens.qr_session_id`, `worksheet_generations.retry_of_generation_id`·`input_transcription_id`)는 Mermaid에 논리 참조로 표시했다.
- 기존 v3 문서의 이전 변경 이력은 아래 8절에 그대로 유지한다.

---

## 8. v2 대비 추가 사항 (v3 문서 기준 이력)

- ⑨ `corrections` 설명 표에 `action`, `feedback_type`, `issue_kinds`, `anchor`, `location_uncertain`, `warnings`, `requires_review` 7개 필드를 추가했다. 원문 교체와 내용 안내, 첨삭 유형과 문제 종류, 원문 연결과 검토 경고를 구분한다.
- 기존 `area`, `original_text`, `ai_initial_content`, `content`, `regions` 등을 재사용한다. `REVIEW`·검증 제외 후보·개수 초과 항목의 별도 보존 구조는 후속 설계 대상이며 이번 표 확장만으로 완성되지 않는다.
- 첫 연동 입력은 JPG/JPEG·PNG 이미지 한 장이며, 원본은 보존하고 EXIF/eXIf 방향을 보정한 동일 PNG를 전사·첨삭·화면 표시의 기준 이미지로 사용한다. PDF는 첫 연동 범위에서 제외한다.
- PNG는 기준 이미지 형식이며 좌표 수치 단위와는 별개다. AI의 `boxes`는 기준 PNG 전체의 0~1 정규화 좌표를 유지하고, 서비스 `regions`의 px/정규화 단위는 A·프론트와 별도 일치시켜야 한다. 요청에 따라 v2의 기존 좌표 설명 행은 수정하지 않았다.
- 기존 v3의 `corrections` 확장 설명은 ⑨ 표를 유지했다. B1에서 추가한 `students`와 `worksheets`의 8개 컬럼·관계를 전체 Mermaid와 ⑤·⑪ 설명 표에 반영하고, 학습지 AI 상태 설명을 현재 코드에 맞췄다.
- B1 내용은 구현된 엔티티와 [DB 변경 SQL](../infra/db/2026-11-26_student_worksheet_common.sql)을 기준으로 한다. 운영 DB에는 아직 적용하지 않았다.
- B5에서 ⑫ `worksheet_saved_results`를 추가했다. 기존 테이블 컬럼 변경은 없으며, `worksheets`의 기존 업무 저장 필드를 실제 저장 시 갱신한다. [B5 DB 변경 SQL](../infra/db/2026-11-27_worksheet_saved_results.sql)은 운영 DB에 아직 적용하지 않았다.
- B6는 B1의 `save_status`, `first_saved_at`, `last_saved_at`, `completed_at`, `last_saved_by`와 B5 저장본 테이블을 재사용한다. 기존 테이블·컬럼·관계·JSON 구조 버전 변경 및 신규 DDL은 없다. 임시저장 없는 완료는 저장본을 생성하고, 임시저장 후 완료는 같은 행을 최종 내용으로 갱신한다.
- B7 학생 결과물·홈 최근 작업 목록은 기존 학습지·학생·업로더 필드와 저장본 존재 여부를 조회한다. 테이블·컬럼·관계·인덱스·JSON 구조 변경 및 신규 DDL은 없다. 완료 저장본의 기관 내 읽기 권한 확장만 관련 설명에 반영했다.
- B8은 `comments`에 분류 관련 4개 컬럼·보충 대상 FK·인덱스를 추가했다. [B8 DB 변경 SQL](../infra/db/2026-11-27_comment_feedback_classification.sql)은 운영 DB에 아직 적용하지 않았다. 새 저장 JSON은 코멘트 분류를 포함하는 v2이고 v1 호환을 유지한다. 성장 전용 테이블·단어 수 컬럼은 추가하지 않고, 완료 스냅샷과 연결된 불변 전사문에서 조회 시 계산한다.
- B10·B11 수동 인사이트 MVP에서 ⑬ `student_insights` 하나를 추가했다. 기존 테이블 컬럼과 학습지 저장 JSON 구조는 유지한다. 자동 생성·예약 갱신·생성 작업/인사이트 이력 테이블은 추가하지 않았다.
