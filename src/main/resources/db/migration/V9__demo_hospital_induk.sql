-- 시연 병원을 '인덕대학교'로 (2026-12-06 사용자 요청). 실제 서비스 흐름(목록·검색·상세·지도·길찾기)에서
-- 출입 감지 장치 demo-1이 센 대기 인원이 보이게 한다. 실제 병원이 아니므로 is_demo = TRUE 그대로
-- (공공데이터 동기화는 is_demo 병원을 건드리지 않음, 화면에는 '시연' 표시).
-- 위치: 서울특별시 노원구 초안산로 12, 좌표 37.63139, 127.05474 (위키백과 Induk University).
-- 전화번호는 학교 대표번호로 전화가 가지 않게 비워 둠.
-- 시연이 끝나면 지우는 방법: docs/api-spec.md '시연 장치' 절의 SQL을 새 마이그레이션으로 추가.
UPDATE hospital
SET name = '인덕대학교',
    type_name = '의원',
    phone = NULL,
    address = '서울특별시 노원구 초안산로 12',
    lat = 37.63139,
    lng = 127.05474
WHERE is_demo AND id = (SELECT hospital_id FROM device WHERE id = 'demo-1');

UPDATE device SET room_name = '인덕대학교 시연 대기실' WHERE id = 'demo-1';
