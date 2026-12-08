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
- **생활 도움** (12/8): 어르신 요청 전체, 학생 직접 연결, 활동 확인(인정 시간), 취소. 학생 봉사자 목록과 확인된 시간 합계. 흐름은 [help.md](help.md).
- **문서 쉽게 보기** (12/8): 최근 14일 날짜별 글자·사진 풀이 횟수, 실패, 평균 걸린 시간, AI 켜짐 여부. 문서 내용·사진은 저장하지 않으므로 볼 수 없음(`document_log`에는 종류·성공·시간만).
- **운영자 계정** (12/8): 병원 직원용 계정 만들기·비밀번호 바꾸기·지우기.

## 계정 종류 (12/8, 12/7 회의 "병원별 운영자 페이지")

- **전체 관리자**: `.env`의 `ADMIN_BOOTSTRAP_LOGIN/PASSWORD`로 만든 계정(`hospital_id` 비어 있음). 모든 탭.
- **병원 계정**: 전체 관리자가 만든 계정(`hospital_id` 있음). 자기 병원의 대기 인원·평균 진료시간만 보고 바꿈. 다른 병원·회원·생활 도움·계정 API는 403.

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
| GET | `/api/admin/me` | 내 운영자 계정(전체 관리자/어느 병원) |
| GET·POST | `/api/admin/accounts` | 운영자 계정 목록 · 병원 계정 만들기 (전체 관리자만) |
| PUT | `/api/admin/accounts/{id}/password` | 병원 계정 비밀번호 바꾸기 |
| DELETE | `/api/admin/accounts/{id}` | 병원 계정 지우기 |
| GET | `/api/admin/help/requests` · `/api/admin/help/students` | 생활 도움 요청 · 학생 봉사자 |
| POST | `/api/admin/help/requests/{id}/assign` · `/confirm` · `/cancel` | 학생 연결 · 활동 확인(`{"hours": 2}`) · 취소 |
| GET | `/api/admin/documents/stats` | 문서 쉽게 보기 사용 현황 |

회원 본인용으로 `PUT /api/me/nickname`(내 닉네임 바꾸기)도 있습니다.
