# 아이디·비밀번호 가입과 찾기

소셜 로그인([social-login.md](social-login.md))과 함께 **아이디·비밀번호로도 가입**할 수 있습니다. 아이디·비밀번호를 잊으면 **가입 때 넣은 이메일로 6자리 인증번호**를 받아 찾습니다. 전화번호는 받지 않습니다.

## API (`/api/auth`, Swagger 태그 "아이디 로그인")

| 요청 | 하는 일 |
|---|---|
| `GET /login-id/available?loginId=` | 아이디 중복 확인 → `{ available }` |
| `POST /signup` `{ loginId, password, email, nickname? }` | 가입 → `201 { token }` (바로 로그인) |
| `POST /login` `{ loginId, password }` | 로그인 → `{ token }` |
| `POST /find-id/code` `{ email }` | 아이디 찾기 인증번호 메일 → `204` |
| `POST /find-id` `{ email, code }` | 인증번호가 맞으면 `{ loginId, createdAt }` |
| `POST /password-reset/code` `{ loginId, email }` | 아이디·이메일이 맞으면 인증번호 메일 → `204` |
| `POST /password-reset` `{ loginId, email, code, newPassword }` | 새 비밀번호로 바꿈 → `204` |

- 아이디: 영문·숫자·`_` 4~20자, 대소문자 구분 없이 소문자로 저장. 비밀번호: 8~64자, BCrypt로 저장. 이메일 하나에 아이디 하나.
- 비밀번호를 5번 틀리면 그 아이디는 5분 동안 `429`. 마지막으로 틀린 지 1시간 지나면 틀린 횟수를 잊습니다.
- 인증번호: 10분 유효, 5번 틀리면 무효, 같은 이메일로 다시 받기는 1분 뒤부터(`429`), 같은 이메일·용도로는 1시간에 5번까지(`429`, 6자리를 계속 맞혀 보는 것 막기). 서버 메모리에만 두므로 서버를 다시 켜면 다시 받아야 합니다.
- 접속한 곳(IP, Cloudflare의 `CF-Connecting-IP`)마다 `/api/auth/**`와 `/api/admin/login`의 POST는 10분에 30번까지(`429`, `config/AuthRateLimit.kt`). 여러 아이디에 흔한 비밀번호를 돌려 보는 공격과 대량 가입 막기.
- 인증번호 받기는 가입하지 않은 이메일이어도 똑같이 `204`입니다(남의 이메일로 가입 여부를 알아내지 못하게, 12/24). 메일은 뒤에서 보내며 실패하면 서버 로그에만 남습니다. 회원가입의 "이미 쓰는 이메일" `409`로는 여전히 알 수 있습니다.
- 탈퇴(`DELETE /api/me`)하면 이름·아이디·비밀번호·이메일·소셜 회원 번호·학교와 도움 요청의 연락처·만날 곳을 지워서 같은 아이디·이메일로 다시 가입할 수 있습니다.
- `GET /api/me`의 `provider`가 `LOCAL`이면 아이디 가입이고 `loginId`가 함께 옵니다.

## 메일 설정 (운영: 맥미니 `~/dowadream-server/.env`)

메일 설정이 없으면 가입·로그인은 되지만 찾기의 인증번호 요청이 `503`("이메일 보내기가 아직 준비되지 않았어요")을 돌려줍니다.

| 이름 | 값 |
|---|---|
| `SPRING_MAIL_HOST` | 예: `smtp.gmail.com` |
| `SPRING_MAIL_PORT` | 기본 `587` (STARTTLS) |
| `SPRING_MAIL_USERNAME` | 보내는 메일 계정 (예: Gmail 주소) |
| `SPRING_MAIL_PASSWORD` | Gmail이면 **앱 비밀번호** 16자리 (구글 계정 → 보안 → 2단계 인증 켜기 → 앱 비밀번호). 띄어쓰기 없이 |
| `MAIL_FROM` | 보내는 사람 주소. 비우면 `SPRING_MAIL_USERNAME` |

넣은 뒤 `cd ~/dowadream-server && docker compose up -d`. 메일 서버 상태는 `/actuator/health`에 넣지 않았습니다(메일이 잠깐 안 돼도 자동 배포가 롤백하지 않게).

## 코드 위치
- `account/` (AccountController·AccountService, EmailCodes 인증번호, LoginAttempts 로그인 잠금, AccountMailer 메일), `db/migration/V7__member_local_account.sql`
- 프론트: `src/pages/LoginPage.tsx`, `SignupPage.tsx`, `FindIdPage.tsx`, `FindPasswordPage.tsx`, `src/components/FormField.tsx`, `src/lib/finishLogin.ts`
