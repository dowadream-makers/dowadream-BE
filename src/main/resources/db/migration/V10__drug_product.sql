-- 식약처 의약품 제품 허가정보 (공공데이터포털 15095677). 문서 쉽게 보기에서 약 이름이 실제로 있는지 대조할 때 씀
-- 이름 맞추기용 열쇠는 서버가 읽어 들일 때 계산한다(규칙을 바꿔도 다시 받을 필요 없게)
CREATE TABLE drug_product (
    item_seq    TEXT PRIMARY KEY,              -- 품목기준코드
    item_name   TEXT NOT NULL,                 -- 제품명 (예: 아모디핀정(암로디핀캄실산염))
    entp_name   TEXT,                          -- 업체명
    kind        TEXT,                          -- 전문의약품 / 일반의약품
    ingredients TEXT,                          -- 주성분 (응답에 있을 때만)
    cancelled   BOOLEAN NOT NULL DEFAULT FALSE, -- 허가 취소·취하
    synced_at   TIMESTAMPTZ NOT NULL
);
