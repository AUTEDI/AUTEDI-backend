-- MySQL 8. 기존 v2 스키마에 1회 적용. ddl-auto=update로 이미 추가된 컬럼에 중복 실행하지 않는다.
-- 기존 학생·메모·첨삭 데이터는 변경하지 않는다. NULL updated_at은 응답에서 created_at을 사용한다.
ALTER TABLE students ADD COLUMN deleted_at DATETIME(6) NULL;
ALTER TABLE student_memos ADD COLUMN updated_at DATETIME(6) NULL;
ALTER TABLE student_memos ADD COLUMN deleted_at DATETIME(6) NULL;
