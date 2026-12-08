-- 12/7 회의: 생활 도움 요청을 학생 봉사로 연결 + 운영자 페이지에서 생활 도움·문서 쉽게 보기 관리

-- 회원 역할: 어르신(도움 받는 사람) / 학생(봉사자). 처음 생활 도움 화면에서 고른다
ALTER TABLE member
    ADD COLUMN role         TEXT,   -- ELDER, STUDENT (null = 아직 안 고름)
    ADD COLUMN school_name  TEXT,   -- 학생만
    ADD COLUMN school_level TEXT;   -- 학생만: UNIV(비교과), HIGH·MIDDLE(봉사시간)

CREATE TABLE help_request (
    id           BIGSERIAL PRIMARY KEY,
    requester_id BIGINT NOT NULL REFERENCES member (id),
    kind         TEXT NOT NULL,                 -- HOSPITAL(병원 동행), PAPER(서류 발급), PHONE(휴대폰 사용), OTHER
    memo         TEXT,
    place        TEXT NOT NULL,                 -- 만날 곳 (예: 월계역 1번 출구)
    lat          DOUBLE PRECISION,              -- 만날 곳 대략 좌표 (가까운 학생에게 먼저 보여 주려고)
    lng          DOUBLE PRECISION,
    meet_at      TIMESTAMPTZ NOT NULL,          -- 만날 시각
    contact      TEXT,                          -- 연락처 (선택, 연결된 학생과 운영자만 봄)
    status       TEXT NOT NULL DEFAULT 'OPEN',  -- OPEN, MATCHED, DONE, CONFIRMED, CANCELED
    helper_id    BIGINT REFERENCES member (id),
    matched_at   TIMESTAMPTZ,
    done_at      TIMESTAMPTZ,                   -- 학생이 '도움 마침'을 누른 시각
    confirmed_at TIMESTAMPTZ,                   -- 운영자가 활동을 확인한 시각 (확인서 발급 가능)
    hours        NUMERIC(4, 1),                 -- 운영자가 인정한 활동 시간
    admin_note   TEXT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_help_status ON help_request (status, meet_at);
CREATE INDEX idx_help_requester ON help_request (requester_id);
CREATE INDEX idx_help_helper ON help_request (helper_id);

-- 문서 쉽게 보기 사용 기록: 문서 내용·사진은 남기지 않고 횟수·걸린 시간·성공 여부만
CREATE TABLE document_log (
    id          BIGSERIAL PRIMARY KEY,
    member_id   BIGINT,
    kind        TEXT NOT NULL,      -- TEXT(글자 풀이), IMAGE(사진 풀이)
    ok          BOOLEAN NOT NULL,
    status      INT,                -- 실패했을 때 응답 코드
    millis      INT NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_document_log_created ON document_log (created_at);
