-- 학생 봉사자는 운영자가 확인한 뒤에만 수락할 수 있게 + 신고 (12/18 자문: 도우러 오는 사람을 믿을 수 있어야 함)
ALTER TABLE member ADD COLUMN helper_status TEXT;   -- 학생만: PENDING(확인 기다림), APPROVED(승인), BLOCKED(막음)
UPDATE member SET helper_status = 'PENDING' WHERE role = 'STUDENT' AND deleted_at IS NULL;

CREATE TABLE help_report (
    id          BIGSERIAL PRIMARY KEY,
    request_id  BIGINT NOT NULL REFERENCES help_request (id),
    reporter_id BIGINT NOT NULL REFERENCES member (id),
    reason      TEXT NOT NULL,                      -- NO_SHOW, MONEY, RUDE, OTHER
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    handled_at  TIMESTAMPTZ,                        -- 운영자가 확인을 마친 시각
    UNIQUE (request_id, reporter_id)
);
