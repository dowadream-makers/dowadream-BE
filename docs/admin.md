# 관리자 페이지 (/admin)

프론트 주소 뒤에 `/admin`을 붙여 들어갑니다. 앱 회원과 따로 만든 **운영자 계정**으로만 로그인합니다.

## 운영자 계정 만들기

서버 `.env`에 두 줄을 넣고 서버를 다시 켭니다 (비밀번호 8자 이상, 줄 끝에 `#` 주석 금지).

```
ADMIN_BOOTSTRAP_LOGIN=admin
ADMIN_BOOTSTRAP_PASSWORD=여기에-긴-비밀번호
```

- 켤 때마다 이 값으로 계정을 만들거나, 비밀번호가 다르면 이 값으로 바꿉니다. 비밀번호를 바꾸려면 `.env`를 고치고 다시 켜면 됩니다.
- 운영자 토큰은 12시간. 비밀번호를 5번 틀리면 5분 동안 막힙니다.
- 계정은 `admin_user` 표에 들어갑니다. `hospital_id`는 비워 두며, 지금은 모든 병원을 관리하는 전체 관리자만 있습니다.

## 화면

- **병원 대기시간**: 운영 중인 병원 전체. 지금 앱에 보이는 값(인원·예상 분·출처), 대기 인원 입력·지우기, 평균 진료시간(분) 고치기.
  - 직원이 넣은 인원은 30분 동안 앱에 보이고, 그 뒤엔 장치 값(3분 이내)이나 "정보 없음"으로 돌아갑니다 (`WaitingCalculator`).
- **회원**: 최근 가입 순 목록, 닉네임·아이디·이메일 검색, 닉네임 고치기, 탈퇴 처리(회원이 직접 탈퇴한 것과 같음).

## API (Swagger "운영자" 태그)

| 메서드 | 주소 | 설명 |
|---|---|---|
| POST | `/api/admin/login` | 운영자 토큰 받기 |
| GET | `/api/admin/members?q=&includeDeleted=` | 회원 목록 |
| PUT | `/api/admin/members/{id}/nickname` | 회원 닉네임 바꾸기 |
| DELETE | `/api/admin/members/{id}` | 회원 탈퇴 처리 |
| GET | `/api/admin/hospitals?q=` | 병원 목록과 대기 상태 |
| PUT | `/api/admin/hospitals/{id}/waiting` | 대기 인원 입력 (`{"people": 4}`, `null`이면 지움) |
| PUT | `/api/admin/hospitals/{id}/consult-minutes` | 평균 진료시간 (`{"avgConsultMin": 6}`) |

회원 본인용으로 `PUT /api/me/nickname`(내 닉네임 바꾸기)도 있습니다.
