"""장치 보고 동시 전송 시험. 로컬에서 켠 서버에 실제 HTTP로 보내고, 저장된 줄 수를 DB에서 센다.

시험용 장치와 보고를 남기므로 지워도 되는 빈 DB에만 쓴다 (로컬 주소가 아니면 멈춤).
  python3 docs/verification/device_report_load.py http://localhost:8080 postgresql://dowadream:dowadream@localhost:5432/dowadream
"""
import hashlib
import http.client
import json
import secrets
import subprocess
import sys
import threading
import time
from collections import Counter
from datetime import datetime, timezone
from urllib.parse import urlparse

url, db = urlparse(sys.argv[1]), sys.argv[2]
LOCAL = ("localhost", "127.0.0.1")
if url.hostname not in LOCAL or urlparse(db).hostname not in LOCAL:
    sys.exit("로컬 서버와 로컬 DB에서만 씁니다.")
KEY, RUN = secrets.token_hex(16), secrets.token_hex(4)


def sql(query):
    return subprocess.run(["psql", db, "-XAtc", query], check=True, capture_output=True, text=True).stdout.strip()


def add_devices(count):
    ids = [f"load-{RUN}-{secrets.token_hex(4)}" for _ in range(count)]
    key_hash = hashlib.sha256(KEY.encode()).hexdigest()
    values = ",".join(f"('{i}', (SELECT min(id) FROM hospital), '{key_hash}')" for i in ids)
    sql(f"INSERT INTO device (id, hospital_id, key_hash) VALUES {values}")
    return ids


def report(seq, timed=True):
    now = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ") if timed else None
    return dict(seq=seq, measuredAt=now, avgWaiting=1.5, maxWaiting=2, samples=60, people=2, inZone=2, waiting=1)


def send(device, body, barrier=None):
    conn = http.client.HTTPConnection(url.hostname, url.port, timeout=30)
    conn.connect()
    if barrier:
        barrier.wait()
    start = time.perf_counter()
    conn.request("POST", f"/api/devices/{device}/reports", json.dumps(body),
                 {"Content-Type": "application/json", "X-Device-Key": KEY})
    res = conn.getresponse()
    data = json.loads(res.read())
    conn.close()
    return res.status, data.get("duplicate"), (time.perf_counter() - start) * 1000


def together(sends):
    barrier, out = threading.Barrier(len(sends)), [None] * len(sends)

    def run(i, device, body):
        out[i] = send(device, body, barrier)

    threads = [threading.Thread(target=run, args=(i, *s)) for i, s in enumerate(sends)]
    [t.start() for t in threads]
    [t.join() for t in threads]
    return out


def ms(results):
    t = sorted(r[2] for r in results)
    return f"응답 ms 중앙 {t[len(t) // 2]:.1f} / 95% {t[int(len(t) * 0.95)]:.1f} / 최대 {t[-1]:.1f} (n={len(t)})"


def summary(results):
    return f"상태·duplicate {dict(Counter((r[0], r[1]) for r in results))}, {ms(results)}"


warm = add_devices(1)[0]
for n in range(500):
    send(warm, report(n))

# 응답 시간은 저장된 줄 수에 따라 달라지므로, 고치기 전·후의 줄 수가 같은 시험을 먼저 잰다
devices, results = add_devices(20), []
for n in range(200):
    results += together([(d, report(n)) for d in devices])
saved = sql(f"SELECT count(*), count(DISTINCT (device_id, seq)) FROM device_report WHERE device_id = ANY('{{{','.join(devices)}}}')")
print(f"[서로 다른 장치 20대 × 200번] 보낸 보고 4000, 저장된 줄|서로 다른 보고 {saved}, {summary(results)}")

device = add_devices(1)[0]
print(f"[한 건씩 차례로 1000번] {summary([send(device, report(n)) for n in range(1000)])}")

for name, timed in (("시각 있음", True), ("시각 없음", False)):
    device, results = add_devices(1)[0], []
    for n in range(200):
        results += together([(device, report(n, timed))] * 20)
    rows = sql(f"SELECT count(*) FROM device_report WHERE device_id = '{device}' GROUP BY seq").split()
    print(f"[같은 보고 20건 × 200번, {name}] 번호당 줄 수 → 횟수 {dict(sorted(Counter(map(int, rows)).items()))}, {summary(results)}")

# 병원의 waiting_status 줄이 아직 없을 때 그 병원 장치 20대의 첫 보고가 겹치는 경우
devices, results = add_devices(20), []
for n in range(20):
    sql("DELETE FROM waiting_status WHERE hospital_id = (SELECT min(id) FROM hospital)")
    results += together([(d, report(n)) for d in devices])
saved = sql(f"SELECT count(*) FROM device_report WHERE device_id = ANY('{{{','.join(devices)}}}')")
print(f"[대기 상태 줄이 없는 병원, 장치 20대 첫 보고 × 20번] 보낸 보고 400, 저장된 줄 {saved}, {summary(results)}")

# 비교 규칙의 알려진 한계 (동시 전송과 무관, 한 건씩 차례로 보냄)
late, early = report(1), dict(report(2), measuredAt="2027-01-01T00:00:00Z")
for name, first, second in (("시각 없이 저장된 뒤 시각이 붙은 재전송", dict(late, measuredAt=None), late),
                            ("재부팅 뒤 번호·값이 같고 시각이 없는 새 보고", early, dict(early, measuredAt=None))):
    device = add_devices(1)[0]
    send(device, first)
    print(f"[한계: {name}] duplicate={send(device, second)[1]}, 저장된 줄 {sql(f'''SELECT count(*) FROM device_report WHERE device_id = '{device}' ''')}")
