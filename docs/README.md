# 도와드림 백엔드 문서

| 문서 | 내용 | 누가 보나 |
|---|---|---|
| [api-conventions.md](api-conventions.md) | API 공통 규약 (주소, JSON, 날짜, 오류 형식, 인증, 버전) | 모두. 새 API를 만들기 전에 먼저 |
| [api-spec.md](api-spec.md) | API 하나하나의 요청·응답 (구현됨 / 예정) | BE, FE, 장치 담당 |
| [fe-integration.md](fe-integration.md) | 프론트가 화면별로 어떤 API를 어떻게 부르는지 | FE |
| [social-login.md](social-login.md) | 구글·카카오·네이버 로그인 흐름, 서버 환경변수, 키 발급 방법 | BE, 팀 (키 발급 담당) |
| [account-login.md](account-login.md) | 아이디·비밀번호 가입·로그인과 이메일 인증번호로 찾기 | BE, FE |
| [admin.md](admin.md) | 운영자·병원 계정 페이지와 그 API, 장치 등록 | BE, FE, 운영자 |
| [help.md](help.md) | 생활 도움 요청과 학생 봉사 연결 흐름, API | BE, FE, 운영자 |
| [document-ai.md](document-ai.md) | 문서 쉽게 보기의 로컬 AI(맥미니 Ollama) 설치·모델·튜닝 | BE, 서버 담당 |
| [backend-roadmap.md](backend-roadmap.md) | 백엔드 고도화 계획 (노원구 공공데이터, 필터, 진료시간, 관리자, 시연 SSE) | BE, 팀 |
| [adr/0001-device-report-lock.md](adr/0001-device-report-lock.md) | 결정 기록: 동시에 온 같은 장치 보고를 행 잠금으로 막은 이유 | BE, 장치 담당 |
| [verification/device-report-duplicate.md](verification/device-report-duplicate.md) | 위 결정의 재현·검증 기록과 다시 해 보는 방법 | BE |

- 실행 중인 서버의 자동 문서(Swagger): https://dowadream-api.stdiodh.cloud/swagger-ui/index.html (로컬: http://localhost:8080/swagger-ui/index.html). 원본 JSON은 `/v3/api-docs`. 둘 다 아이디·비밀번호(서버 .env의 DOCS_USERNAME·DOCS_PASSWORD)를 물어봅니다
- 전체 설계: 프로젝트 공유 폴더 `architecture/software-architecture-plan.md`
- 화면 기준: 최종 시안 `ux-v9/dowadream-final-screens.html` (화면 번호 01~18)

**문서를 고치는 규칙**: API를 추가하거나 바꾸면 같은 커밋에서 `api-spec.md`의 표와 상태를 같이 고칩니다. 응답 모양을 바꾸면 `fe-integration.md`의 타입도 고칩니다. 컨트롤러에는 `@Tag`·`@Operation`·`@Parameter`, 요청·응답 클래스에는 `@field:Schema`로 한국어 설명을 붙여 Swagger에 보이게 합니다 (예: `hospital/HospitalController.kt`).
