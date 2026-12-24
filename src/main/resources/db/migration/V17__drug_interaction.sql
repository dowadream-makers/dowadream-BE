-- 식약처 DUR 품목정보 (공공데이터포털 15059486). 한 문서에 적힌 약끼리 함께 먹으면 안 되는지 볼 때 씀
-- 원본은 제품끼리 짝지은 약 79만 줄이라 다 담지 않고 성분 짝(수백 개)과 제품이 어느 성분인지만 남긴다
CREATE TABLE dur_ingredient (
    source TEXT NOT NULL,        -- DUR_TABOO(병용금기), DUR_EFFECT(효능군 중복)
    code   TEXT NOT NULL,        -- 성분 코드 (예: D000718)
    name   TEXT NOT NULL,        -- 한글 성분 이름
    effect TEXT,                 -- 효능군 (DUR_EFFECT만)
    PRIMARY KEY (source, code)
);
CREATE TABLE dur_item (
    source   TEXT NOT NULL,
    item_seq TEXT NOT NULL,      -- 품목기준코드 (drug_product.item_seq)
    code     TEXT NOT NULL,
    PRIMARY KEY (source, item_seq, code)
);
CREATE TABLE dur_taboo (
    code_a TEXT NOT NULL,        -- 늘 code_a < code_b
    code_b TEXT NOT NULL,
    reason TEXT,                 -- 식약처가 적은 금기 이유
    PRIMARY KEY (code_a, code_b)
);
