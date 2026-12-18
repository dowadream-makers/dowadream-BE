-- 병원 전용 관리 페이지 /hospital (2026-12-18)

-- 병원이 잠깐 직접 정한 예상 대기 분 (override_until 이 지나면 계산값으로 돌아감)
ALTER TABLE waiting_status ADD COLUMN override_minutes INT;
ALTER TABLE waiting_status ADD COLUMN override_until   TIMESTAMPTZ;
ALTER TABLE waiting_status ADD COLUMN override_set_at  TIMESTAMPTZ;

-- 한 분 진료 시간을 무엇으로 맞췄는지 (병원 기록 파일 내용은 저장하지 않고 숫자만)
ALTER TABLE hospital ADD COLUMN consult_basis_method TEXT;        -- MANUAL / DAILY / FILE
ALTER TABLE hospital ADD COLUMN consult_basis_count  INT;         -- 계산에 쓴 환자 수
ALTER TABLE hospital ADD COLUMN consult_basis_from   DATE;
ALTER TABLE hospital ADD COLUMN consult_basis_to     DATE;
ALTER TABLE hospital ADD COLUMN consult_updated_at   TIMESTAMPTZ;
