-- 장치 서버 전송 연결 (2026-12-06). 펌웨어(dowadream-arduino ada34e3) 기본 보고 형식에 맞춤.

-- 보고에 새로 오는 값
ALTER TABLE device_report ADD COLUMN seq       BIGINT;   -- 장치별 증가 번호 (재전송 중복 확인·검증용)
ALTER TABLE device_report ADD COLUMN samples   INT;      -- 평균을 낸 1초 측정 횟수
ALTER TABLE device_report ADD COLUMN people    INT;      -- 보낼 때 보인 전체 인원
ALTER TABLE device_report ADD COLUMN in_zone   INT;      -- 보낼 때 대기 구역 안 인원
ALTER TABLE device_report ADD COLUMN measured_at_from_device BOOLEAN NOT NULL DEFAULT TRUE; -- FALSE면 장치가 시각을 몰라 받은 시각으로 채움
CREATE INDEX idx_device_report_device_seq ON device_report (device_id, seq);

-- 서버가 대기 인원을 정하는 방식. 펌웨어를 다시 올리지 않고 서버에서 바꿈.
--   NORMAL: 최근 3분 평균 대기 인원 × 병원 보정계수
--   DEMO  : 방금 온 보고의 평균 대기 인원 그대로(반올림), 보정 없음
ALTER TABLE device ADD COLUMN mode TEXT NOT NULL DEFAULT 'NORMAL';

-- 시연 병원과 장치. 장치 키 원문은 저장하지 않고 SHA-256만 둔다 (키는 보드 설정 화면에만 넣음).
INSERT INTO hospital (name, type_name, phone, address, lat, lng, doctor_total, specialist_total, avg_consult_min, waiting_factor, is_demo)
VALUES ('도와드림 시연 의원', '의원', '02-000-0000', '시연용 병원 (실제 주소 없음, 대기 인원은 출입 감지 장치 값)', 37.6544, 127.0568, 1, 1, 5, 1.0, TRUE);

INSERT INTO hospital_department (hospital_id, dept_code, dept_name, specialist_count)
SELECT id, '01', '내과', 1 FROM hospital WHERE is_demo AND name = '도와드림 시연 의원';

INSERT INTO device (id, hospital_id, room_name, key_hash, mode)
SELECT 'demo-1', id, '시연 대기실', '2685b5fe35ae22dcd3287ec2b91ac9cecd613c19e08d5d71e5cc8d150196a691', 'DEMO'
FROM hospital WHERE is_demo AND name = '도와드림 시연 의원';
