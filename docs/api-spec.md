# API 명세

공통 규칙(JSON 모양, 오류, 날짜, 인증)은 [api-conventions.md](api-conventions.md)를 따릅니다. 여기엔 API별 내용만 적습니다.

상태: ✅ 구현됨 · 🕐 예정(모양 확정, 아직 없음) · 💭 미정(필요하면 논의)

## 한눈에 보기

| 상태 | 메서드·주소 | 설명 | 쓰는 곳 |
|---|---|---|---|
| ✅ | `GET /api/hospitals` | 병원 목록 (진료과·이름·id로 거르기, 거리순) | 06, 07, 15 |
| ✅ | `GET /api/hospitals/{id}` | 병원 하나 | 08, 09, 10 |
| ✅ | `GET /api/hospitals/updated-at` | 공공데이터를 마지막으로 받은 시각 (`basis` 심평원, `hours` 국립중앙의료원) | 서비스 안내 |
| ✅ | `GET /api/symptoms` | 증상 칩과 진료과 안내 | 03, 04, 06 안내 줄 |
| ✅ | `POST /api/devices/{deviceId}/reports` | 장치 보고 (평소 60초, 시연 10초마다) | ESP32 |
| ✅ | `GET /api/devices/{deviceId}/status` | 시연 장치 실시간 현황과 최근 보고 10개 (로그인 없이, 시연 병원 장치만) | 01 홈 |
| ✅ | `GET /api/auth/providers` | 키가 설정된 소셜 로그인 목록 | 14 |
| ✅ | `GET /api/auth/{google\|kakao\|naver}/start`, `/callback` | 소셜 로그인 (브라우저 이동, JSON 아님) | 14 |
| ✅ | `GET /api/auth/login-id/available`, `POST /api/auth/signup`, `/login` | 아이디·비밀번호 가입·로그인 ([account-login.md](account-login.md)) | 14 |
| ✅ | `POST /api/auth/find-id/code`, `/find-id`, `/password-reset/code`, `/password-reset` | 이메일 인증번호로 아이디·비밀번호 찾기 | 14 |
| ✅ | `GET /api/me`, `DELETE /api/me` | 내 회원 정보, 탈퇴 | 로그인 직후, 13·15 |
| 🕐 | `POST /api/admin/login` | 관리자 로그인 → 토큰 | 관리자 화면 |
| 🕐 | `GET /api/admin/hospitals/{id}` | 관리자용 병원 상태 (센서 마지막 수신 등) | 관리자 화면 |
| 🕐 | `PUT /api/admin/hospitals/{id}/waiting` | 접수 대기 인원 입력 | 관리자 화면 |
| 🕐 | `PUT /api/admin/hospitals/{id}/settings` | 평균 진료시간·보정계수 | 관리자 화면 |
| ✅ | `PUT /api/admin/devices/{deviceId}/mode` | 시연 모드(DEMO/NORMAL) 바꾸기, 전체 관리자만 (12/18, 자세히는 admin.md) | /hospital |
| ✅ | `/api/admin/hospitals/{id}/page`·`override`·`waiting-factor`·`devices` | 병원 전용 페이지 (12/18, admin.md) | /hospital |
| 🕐 | `POST /api/devices/{deviceId}/frames` | (시연 모드) 1초마다 레이더 점 좌표 | ESP32 |
| 🕐 | `GET /api/devices/{deviceId}/live` | (시연 화면) 점 좌표 실시간 SSE | `/admin/radar` |
| 🕐 | 병원 응답에 `openNow`, `hours` 추가 | 진료시간 (국립중앙의료원 동기화 후) | 06, 08 |
| 💭 | `POST /api/help-requests` | 생활 도움 요청 (17, 시안상 "준비 중") | 17 |
| ✅ | `GET /api/documents/ai-status`, `POST /api/documents/explain`, `POST /api/documents/explain-image`(`/stream`) | 문서 쉽게 보기의 'AI로 더 쉽게': 휴대폰이 읽은 글자(사진 아님)를 맥미니 로컬 모델이 풀어 씀 ([document-ai.md](document-ai.md)) | 16 |

회원가입·로그인은 소셜 로그인([social-login.md](social-login.md))과 아이디·비밀번호([account-login.md](account-login.md)) 두 가지입니다. 관심 병원 저장 API는 아직 없고 브라우저에 저장합니다.

---

## ✅ GET /api/hospitals

병원 목록. 조건은 함께 쓸 수 있고, 모두 선택입니다.

| 쿼리 | 타입 | 설명 |
|---|---|---|
| `dept` | string | 진료과목코드. 이 과가 있는 병원만 (`05` = 정형외과) |
| `q` | string | 병원 이름에 이 글자가 들어간 병원만 |
| `ids` | number[] | 이 id들만 (`ids=4,6`). 관심 병원 목록용. 빈 값이면 `[]` |
| `lat`, `lng` | number | 사용자 위치. 둘 다 있으면 `distanceM`을 채우고 **가까운 순**. 없으면 이름순 |

응답 `200`: `Hospital[]`

```json
[
  {
    "id": 4,
    "name": "가상 바른정형외과의원",
    "deptName": "정형외과",
    "departments": ["정형외과"],
    "typeName": "의원",
    "phone": "02-000-0000",
    "address": "가상 병원 (실제 주소 없음)",
    "lat": 37.6583,
    "lng": 127.0568,
    "specialistTotal": 2,
    "deptSpecialistCount": 2,
    "distanceM": 446,
    "waiting": {
      "people": 4,
      "minutes": 15,
      "level": "NORMAL",
      "source": "ADMIN",
      "updatedAt": "2026-11-23T11:42:24.847Z"
    },
    "demo": true
  }
]
```

| 필드 | 타입 | 설명 |
|---|---|---|
| `deptName` | string \| null | 카드의 "정형외과 · 450m" 자리. `dept`로 찾았으면 그 과, 아니면 첫 진료과, 진료과 정보가 없으면 종별(`의원`) |
| `departments` | string[] | 이 병원의 진료과 전체 |
| `specialistTotal` | number \| null | 병원 전체 전문의 수(모든 진료과). 없으면 숨김 |
| `deptSpecialistCount` | number \| null | `deptName` 진료과의 전문의 수. 진료과 정보가 없으면 null |
| `distanceM` | number \| null | 직선거리(미터). 위치를 안 보냈거나 병원 좌표가 없으면 null |
| `waiting` | object \| null | **null = "정보 없음"** (최근 30분 관리자 입력도, 최근 3분 센서 보고도, 병원 안내도 없음) |
| `waiting.people` | number \| null | 대기 인원. 병원 안내(`HOSPITAL`)만 있고 인원 정보가 없으면 null |
| `waiting.minutes` | number | 예상 대기 분 (5분 단위로 올림. 병원 안내면 병원이 정한 분) |
| `waiting.level` | `RELAXED` \| `NORMAL` \| `BUSY` \| `FULL` | 여유 0–2 / 보통 3–5 / 혼잡 6–9 / 포화 10+ |
| `waiting.source` | `ADMIN` \| `SENSOR` \| `HOSPITAL` | 접수 입력값 / 센서값 / 병원이 잠깐 정한 예상 시간(병원 안내, 12/18) |
| `waiting.updatedAt` | ISO 시각 | 마지막 확인 시각 ("3분 전 확인") |
| `demo` | boolean | 시연용 가상 병원이면 true |

계산 규칙: README "대기시간 계산" 참고 (`waiting/WaitingCalculator.kt`).

## ✅ GET /api/hospitals/{id}

병원 하나. 응답 모양은 목록의 한 항목과 같습니다. `lat`, `lng` 쿼리를 주면 `distanceM`을 채웁니다. `dept`를 주면 목록과 같은 진료과(`deptName`)를 보여 줍니다.
없는 id면 `404 NOT_FOUND`.

## ✅ GET /api/symptoms

증상 칩 전체. 진단이 아니라 "어느 과로 가 보세요" 안내용입니다.

응답 `200`: `Symptom[]` (화면에 보일 순서대로 정렬됨)

```json
[
  { "id": 6, "name": "무릎이 아파요", "category": "자주 찾는 증상", "deptCode": "05", "deptName": "정형외과", "emergency": false },
  { "id": 7, "name": "콧물·코막힘", "category": "감기·코·목", "deptCode": "13", "deptName": "이비인후과", "emergency": false }
]
```

- `category == "자주 찾는 증상"` → 03 화면의 첫 칩 6개. 나머지는 04 화면에서 `category`별로 묶어 보여 줍니다.
- `emergency: true`인 증상은 (현재 없음) 고르면 119 안내(11)로 보냅니다.
- 데이터는 `db/migration/V3__symptom_rules.sql`. 진료과 매칭은 **[추정]**이라 팀·자문 확인 후 새 마이그레이션으로 고칩니다.

## ✅ POST /api/devices/{deviceId}/reports

출입 감지 장치(ESP32-S3)의 보고. 형식은 펌웨어(dowadream-arduino `firmware/radar_wifi/reporter.h`) 기본 형식 그대로이고, 장치를 보조배터리로 옮긴 뒤에는 펌웨어를 다시 올리지 않으므로 **바꾸지 않습니다**. 계산 방식은 서버의 `device.mode`로 바꿉니다.

헤더: `X-Device-Key: <장치 키>` (없거나 틀리면 `401`)

```json
{"deviceId":"demo-1","seq":42,"measuredAt":"2026-12-06T04:40:00Z","avgWaiting":1.50,"maxWaiting":2,"samples":10,"people":2,"inZone":2,"waiting":1}
```

- 대기 인원 = 대기 구역 안에 일정 시간(평소 30초, 보드 `demo` 모드 3초) 이상 머문 사람. `avgWaiting`·`maxWaiting`은 보고 주기 동안 1초마다 잰 값의 평균·최대, `people`·`inZone`·`waiting`은 보낼 때의 순간 값.
- `measuredAt`은 UTC. 장치가 시각을 모르면 `null` → 받은 시각으로 채움.
- 필수: `avgWaiting`, `maxWaiting`, `waiting`. 음수면 `400`. 본문 `deviceId`가 주소와 다르면 `400`.

응답 `200`: `{ "ok": true, "duplicate": false, "sensorWaiting": 2 }`

- 병원 센서 대기 인원: `NORMAL`은 켜진 장치마다 최근 3분(집계 시각 기준) `avgWaiting` 평균을 더한 값 × 병원 보정계수(기본 0.8) 반올림, `DEMO`는 방금 온 `avgWaiting` 반올림(보정 없음).
- 같은 `seq`·같은 값·같은 `measuredAt`이 다시 오면(장치 재전송) 저장하지 않고 `duplicate: true`로 200. 장치는 8초 안에 응답을 못 받으면 다시 보내므로 두 요청이 겹칠 수 있는데, 서버가 장치 줄을 잠그고 하나씩 처리해 **동시에 와도 한 줄만** 남깁니다 ([결정](adr/0001-device-report-lock.md), [검증](verification/device-report-duplicate.md)).
- **번호 재사용**: 장치는 번호를 10개마다 저장해, 재부팅하면 이미 쓴 `seq`가 다시 올 수 있습니다. `seq`가 같아도 값이나 `measuredAt`이 다르면 새 보고로 저장합니다.
- `measuredAt`이 없는 보고는 `seq`와 값만 비교합니다. 그래서 시각 없이 저장된 보고가 시각이 붙어 다시 오면 두 줄이 되고, 재부팅 뒤 번호와 값이 우연히 같은 시각 없는 새 보고는 중복으로 처리됩니다 (알려진 한계).
- `measuredAt`이 3분보다 오래된 보고(쌓였다 늦게 온 것)는 기록만 하고 지금 값은 바꾸지 않음.
- 장치는 2xx면 성공, 408·429·5xx·연결 실패면 쌓았다 재전송, 그 밖의 4xx면 버립니다.
- 등록되지 않은 `deviceId`면 `404`.

## ✅ GET /api/devices/{deviceId}/status

홈 화면 실시간 카드용. 로그인 없이 볼 수 있고 **시연 병원(is_demo)에 붙은 장치만** 응답합니다(그 밖은 `404`).

응답 `200`: `{ deviceId, mode, hospitalId, hospitalName, lastSeenAt, online(마지막 보고 3분 이내), recent: [{ seq, measuredAt, receivedAt, avgWaiting, maxWaiting, waiting, inZone, people, samples }] }` (최신 먼저 10개)

화면에 보이는 대기 인원은 병원 API의 `waiting`(관리자 입력이 30분 동안 우선)을 씁니다.

## 시연 장치

`V8__device_live_report.sql`이 시연 병원 `도와드림 시연 의원`(is_demo, 보정계수 1.0)과 장치 `demo-1`(mode `DEMO`)을 만듭니다. 장치 키 원문은 저장소에 없고 해시만 있습니다(키는 보드 설정 화면에만 넣음).

`V9__demo_hospital_induk.sql`이 이 병원을 `인덕대학교`(서울특별시 노원구 초안산로 12, 37.63139, 127.05474, 내과, 전화번호 없음)로 바꿉니다. is_demo라 공공데이터 동기화가 건드리지 않고, 화면에는 '시연' 표시가 붙습니다.

시연이 끝나면 아래를 새 마이그레이션(지금 마지막 번호 다음, 예: `V19__remove_demo_device.sql`)으로 넣어 main에 푸시합니다. 맥미니 자동 배포가 적용합니다.

```sql
DELETE FROM device_report WHERE device_id = 'demo-1';
DELETE FROM device WHERE id = 'demo-1';
DELETE FROM hospital WHERE is_demo AND name = '인덕대학교';  -- hospital_department·waiting_status는 CASCADE로 함께 지워짐
```

---

## ✅ 소셜 로그인

흐름과 키 설정은 [social-login.md](social-login.md).

### GET /api/auth/providers
응답 `200`: `["kakao", "naver", "google"]` — 서버에 `client-id`가 있는 것만.

### GET /api/auth/{provider}/start → 각 회사 로그인 화면으로 302
### GET /api/auth/{provider}/callback → 프론트 `/login/callback#token=<회원 토큰>` 또는 `#error=cancelled|state|failed`로 302

### GET /api/me
헤더 `Authorization: Bearer <회원 토큰>` (없거나 틀리거나 탈퇴했으면 `401`)
```json
{ "id": 12, "nickname": "어르신", "provider": "KAKAO", "createdAt": "2026-11-25T07:00:00Z" }
```

### DELETE /api/me
탈퇴. `204`. 회원 줄은 남기고 `deleted_at`만 채웁니다(운영자 화면 집계에서 빠짐). 같은 계정으로 다시 로그인하면 새로 가입한 것으로 봅니다.

---

## ✅ 문서 쉽게 보기 (16)
사진은 휴대폰 안에서 글자로 읽고(서버로 안 보냄), 'AI로 더 쉽게'를 누를 때만 읽은 글자를 보냅니다. 서버는 글자를 저장하지 않습니다. 설치·모델은 [document-ai.md](document-ai.md).

### GET /api/documents/ai-status
`{ "available": true }` — `OLLAMA_URL`이 있고 Ollama가 답하면 true (1분마다 확인). false면 버튼을 숨깁니다.

### POST /api/documents/explain
요청 `{ "text": "읽은 글자 (최대 4,000자)" }` → 응답 `{ "summary": "한두 문장", "points": ["쉬운 문장", ...], "unverifiedNumbers": ["원문에 없는 숫자"], "model": "gemma4:12b", "drugs": [{ "name": "아모디핀정", "status": "CONFIRMED", "suggestions": [] }], "unverifiedDrugs": ["원문에 없는 약 이름"], "kind": "HOSPITAL", "kindName": "병원·검사 안내", "firstCount": 3 }`.
`points`는 중요한 것부터이고, 앞에서 `firstCount`개가 "먼저 보세요"에 들어갈 문장입니다. `kind`: `DRUG`·`HOSPITAL`·`BILL`·`OFFICE`, 모르면 null.
`drugs.status`: `CONFIRMED` 식약처 목록에 있음 / `CANCELLED` 허가 취소된 약 / `SIMILAR` 비슷한 이름만 있음(`suggestions`) / `NOT_FOUND` 목록에 없음. 서버가 약 목록을 아직 못 받았으면 `drugs`는 빈 배열 ([document-ai.md](document-ai.md) "약 이름 확인").
**로그인한 회원만** (`Authorization: Bearer <회원 토큰>`, 없거나 틀리면 401). 회원마다 1시간에 10번까지(넘으면 429).
한 번에 한 사람씩 처리하고, 기다리는 사람이 5명 이상이거나 60초 넘게 기다리면 503. 모델 답이 JSON이 아니면 502.

### POST /api/documents/explain-image
요청 `{ "image": "<JPEG base64, 긴 변 1,600px 안팎>" }` → 응답은 explain과 같고 `text`(모델이 사진에서 옮겨 적은 글자)가 더 있음.
사진을 Gemma 4가 직접 읽음(휴대폰 글자 인식이 틀리는 문서용). **사진은 디스크·DB·로그에 남기지 않고 메모리에서만 쓰고 버림.** 로그인 회원만, explain과 횟수를 같이 셈. 글자를 못 찾으면 422.

### POST /api/documents/explain-image/stream
explain-image와 같은 요청, 응답은 `text/event-stream`: `data: {"delta":"글 조각"}` 여러 번 → `data: {"result":{...}}`. 실패는 흐름 안에서 `data: {"error":{"status":503,"message":"..."}}`. 화면이 delta를 모아 AI가 읽는 글자를 바로 보여 줌.
속도(12/4 맥미니 M6 측정): gemma4:12b는 초당 약 21토큰을 씀. 모델은 메모리에 올라 있어 로딩 0초, 사진 처리 2~8초, 나머지는 답을 써내는 시간(글자 옮겨 적기 + 요약 500~900토큰 → 25~45초).

## 🕐 관리자 API (예정)

모두 `Authorization: Bearer <토큰>` 필요. 다른 병원 데이터를 고치면 `403 FORBIDDEN`.

### POST /api/admin/login
```json
요청 { "loginId": "wolgye-01", "password": "..." }
응답 200 { "token": "...", "hospitalId": 4, "expiresAt": "2026-11-24T11:00:00Z" }
실패 401 UNAUTHORIZED
```

### GET /api/admin/hospitals/{id}
```json
{
  "hospital": { ...Hospital... },
  "adminWaiting": 3, "adminUpdatedAt": "...",
  "sensorWaiting": 4, "sensorUpdatedAt": "...",
  "avgConsultMin": 5, "waitingFactor": 0.8,
  "devices": [ { "id": "door-01", "roomName": "진료실1", "lastSeenAt": "...", "lastRssi": -58, "fwVersion": "0.3.1", "demoMode": false } ]
}
```

### PUT /api/admin/hospitals/{id}/waiting
```json
요청 { "people": 3 }        // 0 이상
응답 200 { ...Hospital... } // 계산된 waiting 포함
```

### PUT /api/admin/hospitals/{id}/settings
```json
요청 { "avgConsultMin": 7, "waitingFactor": 0.8 }
응답 200 { ...Hospital... }
```

### PUT /api/admin/devices/{deviceId}/demo-mode
```json
요청 { "enabled": true }
응답 200 { "id": "door-01", "demoMode": true }
```

## 🕐 시연용 레이더 (예정)

### POST /api/devices/{deviceId}/frames (장치, snake_case)
```json
{ "measured_at": "...", "targets": [ { "x": -0.4, "y": 1.6 }, { "x": 1.1, "y": 2.3 } ] }
```
DB에 저장하지 않고 메모리에서 `/live` 구독자에게 바로 넘깁니다.

### GET /api/devices/{deviceId}/live (SSE, 관리자 토큰 필요)
`Content-Type: text/event-stream`, 이벤트 이름 `frame`, 데이터는 위 frames 본문을 camelCase로 바꾼 것.

## 🕐 진료시간 (예정)

국립중앙의료원 진료시간 동기화가 생기면 `Hospital`에 아래 필드를 **추가**합니다(기존 필드는 그대로).

| 필드 | 타입 | 설명 |
|---|---|---|
| `openNow` | boolean \| null | 지금 진료 중인지. null = 진료시간 정보 없음 |
| `hours` | `{ day: 1..8, open: "09:00", close: "18:00" }[]` | 1=월 … 7=일, 8=공휴일 (상세에서만) |

`openNow == false`이면 `waiting`은 null이고 화면은 "진료 시간이 아니에요"를 보여 줍니다.
