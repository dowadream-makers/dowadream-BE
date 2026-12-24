-- 복합제를 성분 구성마다 따로 담게 바꿔서 DUR 자료를 다시 받는다 (공공데이터 사본이라 지워도 됨).
-- 다시 받을 때까지(약 1시간 20분) 약끼리 맞춰 보기는 '확인하지 못했어요'로 나온다. 옛 자료는 단일제에 틀린 금기 경고를 낼 수 있어 두지 않는다.
DELETE FROM dur_taboo;
DELETE FROM dur_item;
DELETE FROM dur_ingredient;
DELETE FROM sync_run WHERE source IN ('DUR_TABOO', 'DUR_EFFECT');
COMMENT ON COLUMN dur_ingredient.code IS '성분 코드 (예: D000718). 복합제는 코드+성분/성분 (예: D000718+ezetimibe/simvastatin)';
