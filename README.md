# 도와드림 백엔드

「도와드림」의 API 서버입니다. Spring Boot 4 + Kotlin, PostgreSQL. 운영 서버는 팀 맥미니의 Docker에서 돌고 https://dowadream-api.stdiodh.cloud 로 공개됩니다.
병원 정보와 대기 인원·예상 대기시간을 프론트에 주고, 진료실 앞 레이더 장치(ESP32 + LD6001A)의 보고를 받습니다.

## 실행

JDK 21이 필요합니다. Gradle은 저장소에 든 `./gradlew`를 씁니다.

```bash
docker compose up -d     # 로컬 PostgreSQL (DB/계정/비밀번호 모두 dowadream)
./gradlew bootRun        # http://localhost:8080
./gradlew test           # 테스트
```

- **API 규약·명세·프론트 연동 가이드: [docs/](docs/README.md)**
- API 문서(Swagger): 운영 https://dowadream-api.stdiodh.cloud/swagger-ui/index.html · 로컬 http://localhost:8080/swagger-ui/index.html (아이디·비밀번호 필요: .env의 DOCS_USERNAME·DOCS_PASSWORD)
  - 로그인이 필요한 API는 오른쪽 위 **Authorize**에 회원 토큰(`bearerAuth`) 또는 장치 키(`deviceKey`)를 넣고 시험합니다.
- 상태 확인: http://localhost:8080/actuator/health
- 처음 실행하면 Flyway가 표를 만들고 월계동 내과 3곳, 증상 칩, 시연용 가상 병원 3곳을 넣습니다(`db/migration`).

다른 DB를 쓰려면 환경변수로 바꿉니다. 목록은 `.env.example`에 있습니다. **비밀번호·API 키는 커밋하지 말고** 로컬은 `.env`, 운영은 맥미니 서버의 `.env`에 넣으세요.

| 환경변수 | 기본값 |
|---|---|
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/dowadream` |
| `DATABASE_USERNAME` / `DATABASE_PASSWORD` | `dowadream` / `dowadream` |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` (쉼표로 여러 개, 운영은 `https://dowadream-makers.web.app` 추가) |

## 폴더 구조

```
src/main/kotlin/kr/dowadream/
├ common/     함께 쓰는 것: 오류 응답, 요청 크기 제한, 거리 계산, 공공데이터 받은 기록(SyncRuns)
├ config/     CORS, API 문서(Swagger), 로그인 요청 횟수 제한
├ waiting/    WaitingCalculator(대기시간 계산, 순수 함수), WaitingStatus(병원별 현재 대기)
├ hospital/   병원 목록·상세 API, 종별·진료과 코드(HospitalTypes)
├ publicdata/ 노원구 병원 공공데이터 하루 1번 동기화
├ symptom/    증상 칩 → 진료과 안내 API
├ device/     장치 보고 수신 API, 장치 키(DeviceKeys)
├ auth/       토큰 만들기·검사(Jwt), 회원 토큰(MemberTokens)
├ member/     회원 (GET/DELETE /api/me)
├ account/    가입·로그인: 아이디·비밀번호, 구글·카카오·네이버, 이메일 인증번호로 찾기
├ help/       생활 도움 요청 ↔ 학생 봉사 연결
├ drug/       식약처 약 목록·함께 먹으면 안 되는 약(DUR) 동기화와 약 이름 확인
├ document/   문서 쉽게 보기 (로컬 AI)
└ admin/      운영자·병원 계정 페이지 API. 다른 기능을 부르기만 하고, 다른 기능은 admin을 부르지 않음
src/main/resources/
├ application.yml
└ db/migration/   Flyway 표·자료 변경 (V1부터 차례로, 이미 올린 파일은 고치지 않음)
docs/              API 규약·명세, 기능별 안내, 결정 기록(adr/), 검증 기록(verification/)
```

기능 패키지끼리는 한 방향으로만 부릅니다. 서로 돌아가며 부르게 되면 `PackageDependencyTest`가 실패합니다.

## API

| API | 설명 |
|---|---|
| `GET /api/hospitals?dept=&q=&ids=&lat=&lng=` | 진료과·이름·id로 거르고, 위치를 주면 가까운 순. 대기 정보 포함 |
| `GET /api/hospitals/{id}` | 병원 하나 |
| `GET /api/symptoms` | 증상 칩과 진료과 안내 |
| `POST /api/devices/{deviceId}/reports` | 장치 보고, 평소 60초·시연 10초마다 (헤더 `X-Device-Key`) |
| `GET /api/auth/providers`, `/api/auth/{회사}/start` | 소셜 로그인 ([docs/social-login.md](docs/social-login.md)) |
| `POST /api/auth/signup`, `/login`, `/find-id`, `/password-reset` 등 | 아이디·비밀번호 가입·로그인과 찾기 ([docs/account-login.md](docs/account-login.md)) |
| `GET /api/me`, `DELETE /api/me` | 내 정보, 탈퇴 (회원 토큰) |
| `/api/help/**` | 생활 도움 신청·수락·마침 (회원 토큰, [docs/help.md](docs/help.md)) |
| `/api/documents/**` | 문서 쉽게 풀기 ([docs/document-ai.md](docs/document-ai.md)) |
| `/api/admin/**` | 운영자·병원 계정 페이지 (운영자 토큰, [docs/admin.md](docs/admin.md)) |

`waiting`이 `null`이면 "정보 없음"입니다. 자세한 요청·응답과 예정 API는 [docs/api-spec.md](docs/api-spec.md).

## 대기시간 계산 (`WaitingCalculator`)

1. 관리자 입력이 30분 이내면 그 값
2. 아니면 센서 보고가 3분 이내면 `round(켜진 장치마다 최근 3분 평균 인원의 합 × 병원 보정계수, 기본 0.8)`
3. 둘 다 없으면 정보 없음
4. 병원이 예상 시간을 잠깐 직접 정했으면(30·60·120분 동안) 분은 그 값을 보여 줌
- 예상 분 = `ceil(대기 인원 × 평균 진료시간 ÷ max(의사 수, 1) ÷ 5) × 5`
- 혼잡 단계: 여유 0–2 / 보통 3–5 / 혼잡 6–9 / 포화 10+

## 장치 등록과 테스트

장치 키 원문은 저장하지 않고 SHA-256만 DB에 넣습니다.

```bash
KEY=아주-긴-랜덤-문자열
HASH=$(printf %s "$KEY" | sha256sum | cut -d' ' -f1)
psql ... -c "INSERT INTO device (id, hospital_id, room_name, key_hash) VALUES ('door-01', 1, '진료실1', '$HASH')"

# 장치 없이 curl로 보고 흉내
curl -X POST localhost:8080/api/devices/door-01/reports \
  -H "X-Device-Key: $KEY" -H 'Content-Type: application/json' \
  -d '{"deviceId":"door-01","seq":812,"measuredAt":"2026-12-07T01:31:00Z","avgWaiting":3.60,"maxWaiting":5,"samples":60,"people":4,"inZone":4,"waiting":4}'
```

### 같은 보고가 동시에 와도 한 번만 저장

- **문제**: 장치는 응답이 8초 안에 없으면 같은 보고를 다시 보냅니다. 두 요청이 겹치면 둘 다 "처음 온 보고"로 보여 두 줄이 저장됐습니다.
- **방법**: 저장하기 전에 그 장치 줄을 잠가(`SELECT … FOR NO KEY UPDATE`) 같은 장치의 보고를 하나씩 처리합니다. 재부팅하면 번호가 다시 쓰일 수 있어 번호만으로 유일 제약을 걸면 진짜 보고를 잃기 때문입니다.
- **결과**: 로컬 PostgreSQL 16에서 같은 보고 20건 동시 전송을 200번 되풀이해 200번 모두 한 줄이었습니다(고치기 전에는 대부분 여러 줄). 서로 다른 장치 20대의 보고 4,000건은 모두 저장됐습니다.
- **재현**: 빈 로컬 DB로 서버를 켜고 `python3 docs/verification/device_report_load.py http://localhost:8080 postgresql://dowadream:dowadream@localhost:5432/dowadream`

자세히: [결정](docs/adr/0001-device-report-lock.md) · [검증 기록과 한계](docs/verification/device-report-duplicate.md)

## 운영 서버 (맥미니)

- 주소: https://dowadream-api.stdiodh.cloud (Cloudflare Tunnel), 상태 확인 `/actuator/health`
- **main에 push하면 3분 안에 자동으로 빌드·배포**됩니다. 새 버전이 상태 확인에 실패하면 이전 버전으로 되돌립니다.
- 서버는 `Dockerfile`로 이미지를 만들고, DB는 같은 맥미니의 PostgreSQL 16 컨테이너입니다. 매일 03:30 백업.
- 운영 설정(비밀번호, `PUBLIC_DATA_KEY`, 소셜 로그인 키, 메일 설정 등)은 맥미니 `~/dowadream-server/.env`에 있고, 바꾼 뒤 `cd ~/dowadream-server && docker compose up -d`로 반영합니다.

## 아직 없는 것 (계획서 순서)

- 진료시간 밖이면 "진료 시간이 아니에요"
- 시연용 레이더 점 화면 (`/frames`, `/live` SSE)
