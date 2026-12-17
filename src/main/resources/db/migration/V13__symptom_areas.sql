-- 12/17 증상 찾기: 부위 → 증상 2단계 (FE Issue #1)
-- category = 부위 이름(화면의 부위 칸). featured = 첫 화면 '어르신이 많이 찾는 증상'.
-- priority = 부위 안에서 많이 찾는 순(높을수록 위). 첫 화면 칩도 이 순서.
-- 순서 근거: 심평원 자료 65세 이상 다빈도(2015~2025.7, 2025.10 소병훈 의원실 발표: 고혈압·무릎관절증·등통증·당뇨·치주질환·척추병증·급성기관지염·전립선비대·어깨병변),
--   2025 다빈도 상병 통계(노년 입원 1위 백내장, 장염·폐렴·치매 순). 증상으로 안 드러나는 고혈압·당뇨는 칩이 없음.
-- 진료과 안내는 진단이 아니라 "어느 과로 가 보세요" 안내. 화면의 안내 카드 문구는 FE src/lib/symptomGuide.ts (증상 이름이 키).
ALTER TABLE symptom_rule ADD COLUMN featured BOOLEAN NOT NULL DEFAULT FALSE;

-- 기존 17개: 이름은 그대로 두고 부위·순서만 옮김 ('눈이 불편해요'만 '눈이 충혈돼요'로)
UPDATE symptom_rule SET category = '감기·호흡기', priority = 54, featured = TRUE WHERE symptom = '기침·가래';
UPDATE symptom_rule SET category = '뼈·관절·근육', priority = 60, featured = TRUE WHERE symptom = '무릎이 아파요';
UPDATE symptom_rule SET category = '뼈·관절·근육', priority = 58, featured = TRUE WHERE symptom = '허리가 아파요';
UPDATE symptom_rule SET category = '머리·신경',   priority = 47 WHERE symptom = '어지러워요';
UPDATE symptom_rule SET category = '전신·기타',   priority = 40 WHERE symptom = '열·몸살';
UPDATE symptom_rule SET category = '배·소화',     priority = 40 WHERE symptom = '배가 아파요';
UPDATE symptom_rule SET category = '머리·신경',   priority = 48 WHERE symptom = '머리가 아파요';
UPDATE symptom_rule SET category = '코·귀·목',    priority = 40 WHERE symptom = '콧물·코막힘';
UPDATE symptom_rule SET category = '코·귀·목',    priority = 39 WHERE symptom = '목이 아파요';
UPDATE symptom_rule SET category = '코·귀·목',    priority = 36 WHERE symptom = '귀가 아파요';
UPDATE symptom_rule SET category = '배·소화',     priority = 39 WHERE symptom = '소화가 안 돼요';
UPDATE symptom_rule SET category = '배·소화',     priority = 38 WHERE symptom = '속이 쓰려요';
UPDATE symptom_rule SET category = '배·소화',     priority = 35 WHERE symptom = '변비가 있어요';
UPDATE symptom_rule SET category = '배·소화',     priority = 34 WHERE symptom = '설사해요';
UPDATE symptom_rule SET category = '눈',          priority = 39, symptom = '눈이 충혈돼요' WHERE symptom = '눈이 불편해요';
UPDATE symptom_rule SET category = '뼈·관절·근육', priority = 40 WHERE symptom = '어깨가 아파요';
UPDATE symptom_rule SET category = '머리·신경',   priority = 46 WHERE symptom = '손발이 저려요';

INSERT INTO symptom_rule (symptom, category, dept_code, dept_name, priority, featured) VALUES
    -- 이·잇몸 → 치과
    ('이가 아파요',            '이·잇몸',      '49', '치과',           56, TRUE),
    ('잇몸이 붓고 피가 나요',  '이·잇몸',      '49', '치과',           40, FALSE),
    ('이가 시려요',            '이·잇몸',      '49', '치과',           39, FALSE),
    ('틀니가 안 맞아요',       '이·잇몸',      '49', '치과',           38, FALSE),
    ('입안이 헐었어요',        '이·잇몸',      '49', '치과',           37, FALSE),
    -- 눈 → 안과
    ('눈이 흐려요',            '눈',           '12', '안과',           52, TRUE),
    ('눈이 아파요',            '눈',           '12', '안과',           38, FALSE),
    ('눈곱이 많아요',          '눈',           '12', '안과',           37, FALSE),
    -- 감기·호흡기 → 내과
    ('숨쉬기 힘들어요',        '감기·호흡기',  '01', '내과',           40, FALSE),
    ('가슴이 답답해요',        '감기·호흡기',  '01', '내과',           39, FALSE),
    -- 뼈·관절·근육 → 정형외과
    ('관절이 아파요',          '뼈·관절·근육', '05', '정형외과',       39, FALSE),
    ('관절이 부었어요',        '뼈·관절·근육', '05', '정형외과',       38, FALSE),
    ('근육이 아파요',          '뼈·관절·근육', '05', '정형외과',       37, FALSE),
    -- 머리·신경 → 신경과
    ('힘이 빠져요',            '머리·신경',    '02', '신경과',         40, FALSE),
    ('손이 떨려요',            '머리·신경',    '02', '신경과',         39, FALSE),
    ('균형 잡기 어려워요',     '머리·신경',    '02', '신경과',         38, FALSE),
    -- 가슴·심장 → 내과
    ('가슴이 아파요',          '가슴·심장',    '01', '내과',           40, FALSE),
    ('가슴이 두근거려요',      '가슴·심장',    '01', '내과',           39, FALSE),
    ('손발이 부어요',          '가슴·심장',    '01', '내과',           38, FALSE),
    -- 배·소화 → 내과
    ('메스껍고 토해요',        '배·소화',      '01', '내과',           37, FALSE),
    ('배에 가스가 차요',       '배·소화',      '01', '내과',           36, FALSE),
    -- 코·귀·목 → 이비인후과
    ('귀가 먹먹해요',          '코·귀·목',     '13', '이비인후과',     38, FALSE),
    ('목소리가 쉬었어요',      '코·귀·목',     '13', '이비인후과',     37, FALSE),
    ('재채기해요',             '코·귀·목',     '13', '이비인후과',     35, FALSE),
    ('코피가 나요',            '코·귀·목',     '13', '이비인후과',     34, FALSE),
    -- 비뇨기 → 비뇨의학과
    ('소변이 자주 마려워요',   '비뇨기',       '15', '비뇨의학과',     50, TRUE),
    ('소변이 잘 안 나와요',    '비뇨기',       '15', '비뇨의학과',     39, FALSE),
    ('소변볼 때 아파요',       '비뇨기',       '15', '비뇨의학과',     38, FALSE),
    ('소변에 피가 섞여요',     '비뇨기',       '15', '비뇨의학과',     37, FALSE),
    -- 피부 → 피부과
    ('피부가 가려워요',        '피부',         '14', '피부과',         40, FALSE),
    ('두드러기가 났어요',      '피부',         '14', '피부과',         39, FALSE),
    ('발진이 생겼어요',        '피부',         '14', '피부과',         38, FALSE),
    ('피부가 부었어요',        '피부',         '14', '피부과',         37, FALSE),
    -- 마음·잠 → 정신건강의학과 ('자꾸 깜빡해요'는 신경과에서도 봄 — 안내 카드 문구로 알림)
    ('잠을 못 자요',           '마음·잠',      '03', '정신건강의학과', 40, FALSE),
    ('자꾸 깜빡해요',          '마음·잠',      '03', '정신건강의학과', 39, FALSE),
    ('기분이 우울해요',        '마음·잠',      '03', '정신건강의학과', 38, FALSE),
    ('불안하고 초조해요',      '마음·잠',      '03', '정신건강의학과', 37, FALSE),
    -- 전신·기타 → 내과
    ('피곤하고 기운이 없어요', '전신·기타',    '01', '내과',           39, FALSE),
    ('입맛이 없어요',          '전신·기타',    '01', '내과',           38, FALSE),
    ('으슬으슬 추워요',        '전신·기타',    '01', '내과',           37, FALSE),
    ('살이 빠져요',            '전신·기타',    '01', '내과',           36, FALSE),
    -- 항문·직장 → 외과
    ('치질 같아요',            '항문·직장',    '04', '외과',           40, FALSE),
    ('변에 피가 묻어나요',     '항문·직장',    '04', '외과',           39, FALSE),
    ('항문이 아파요',          '항문·직장',    '04', '외과',           38, FALSE),
    -- 여성 건강 → 산부인과
    ('폐경 뒤에 피가 비쳐요',  '여성 건강',    '10', '산부인과',       40, FALSE),
    ('분비물이 이상해요',      '여성 건강',    '10', '산부인과',       39, FALSE),
    ('아랫배·골반이 아파요',   '여성 건강',    '10', '산부인과',       38, FALSE),
    ('생리통이 심해요',        '여성 건강',    '10', '산부인과',       37, FALSE),
    ('생리가 불규칙해요',      '여성 건강',    '10', '산부인과',       36, FALSE);
