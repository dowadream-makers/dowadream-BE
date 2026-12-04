# 문서 쉽게 보기: 로컬 AI (맥미니 Ollama)

화면 16 "문서 쉽게 보기"는 두 단계입니다.

1. **휴대폰 안 (기본, 항상 동작)**: 사진·PDF의 글자를 브라우저에서 읽고(tesseract.js, 한국어), 정해진 규칙으로 어려운 말 풀이·날짜·금액·전화번호·해야 할 일을 정리합니다. 사진과 글자를 서버로 보내지 않습니다. (dowadream-fe `src/lib/ocr.ts`, `src/lib/easyDoc.ts`)
2. **AI로 더 쉽게 (버튼)**: 사용자가 누르면 1에서 읽은 **글자만** 이 서버로 보내고, 서버가 맥미니에서 도는 무료 공개 모델에게 쉬운 말로 풀어 쓰게 합니다. 외부 유료 API는 쓰지 않고, 서버는 글자를 저장하지 않습니다.

서버에 `OLLAMA_URL`이 없거나 Ollama가 꺼져 있으면 2의 버튼만 숨겨지고 1은 그대로 동작합니다.

## 모델: gemma4:12b (기본)

2026-12-04에 확인한 내용입니다.

| 후보 | 라이선스 | Ollama 크기 | 비고 |
|---|---|---|---|
| **gemma4:12b** (기본) | Apache 2.0 (Gemma 4부터. Gemma 3 이하는 Gemma 이용약관) | 약 8GB (q4_K_M) | 글자+이미지 입력, 256K 문맥 |
| qwen3.5:9b (대안) | Apache 2.0 | 약 6.6GB (q4_K_M) | 글자+이미지 입력, 256K 문맥 |

- 둘 다 Apache 2.0이라 파인튜닝·서비스에 써도 됩니다. 바꾸려면 `.env`에 `OLLAMA_MODEL=qwen3.5:9b`.
- 맥미니(32GB)에서 Colima(8GB)·Postgres·백엔드와 함께 돌려도 메모리는 남습니다. **속도와 한국어 품질은 아직 맥미니에서 재 보지 않았습니다.** 설치 후 아래 "확인" 예시로 재 보고 이 표에 적어 주세요.
- 출처: [Gemma 위키백과](https://en.wikipedia.org/wiki/Gemma_(language_model)), [Qwen 위키백과](https://en.wikipedia.org/wiki/Qwen), [ollama.com/library/gemma4](https://ollama.com/library/gemma4/tags), [ollama.com/library/qwen3.5](https://ollama.com/library/qwen3.5/tags)

## 맥미니에 설치 (사용자가 터미널에서 직접)

```bash
brew install ollama
brew services start ollama          # 로그인하면 자동으로 켜짐
ollama pull gemma4:12b              # 약 8GB 받음
curl -s http://localhost:11434/api/version   # {"version":"..."} 이 나오면 됨
```

그다음 `~/dowadream-server/.env`에 한 줄 넣고 백엔드를 다시 켭니다. (줄 끝에 `#` 주석 금지)

```
OLLAMA_URL=http://host.docker.internal:11434
```

```bash
cd ~/dowadream-server && docker compose up -d
```

- 백엔드는 Colima 안 도커에서 돌고 Ollama는 맥미니 본체에서 돕니다. 컨테이너에서 본체로는 `host.docker.internal`로 가는데, **이 주소가 우리 Colima에서 되는지는 아직 확인하지 않았습니다.** `ai-status`가 false면 compose.yml의 backend에 `extra_hosts: ["host.docker.internal:host-gateway"]`를 넣어 보세요.
- Ollama는 기본으로 맥미니 안(127.0.0.1)에서만 열립니다. 인터넷에 직접 열지 마세요. 공개는 백엔드 API만 합니다.

## 확인

```bash
curl -s https://<서버 주소>/api/documents/ai-status     # {"available":true}
curl -s -X POST https://<서버 주소>/api/documents/explain \
  -H 'Content-Type: application/json' \
  -d '{"text":"재검사 기간: 2026. 12. 15.(화) ~ 2026. 12. 31.(목)\n검사 전일 21시 이후 금식하시고, 신분증을 지참하여 내원하시기 바랍니다."}'
```

Swagger의 "문서 쉽게 보기" 묶음에서도 시험할 수 있습니다.

## 엉뚱한 답을 줄이는 장치

- 프롬프트(`src/main/resources/document-ai/system-prompt.txt`): 문서에 없는 날짜·금액·전화번호·병 이름을 지어내지 말 것, 숫자는 그대로 옮길 것, 진단하지 말 것, 깨진 글자는 짐작하지 말 것.
- 온도 0.2, 답은 JSON 모양(`summary`, `points`)으로 고정.
- 서버가 답 속 숫자를 원문 숫자와 비교해 없는 숫자를 `unverifiedNumbers`로 돌려주고, 화면은 "원문에서 찾지 못한 숫자가 있어요"를 띄웁니다. (`21시`→`밤 9시`처럼 12를 뺀 시각은 통과)
- 화면에 항상 "AI 풀이 · 참고용"과 "날짜·돈·약은 원래 문서로 다시 확인하세요"를 보입니다.
- 동시에 한 사람씩만 돌리고(맥미니 부담), 60초 넘게 기다리면 "잠시 뒤에 다시"로 돌려보냅니다.

## 용어 사전

`src/main/resources/document-ai/easy-terms.tsv`(어려운 말, 쉬운 말, 출처를 탭으로 구분)에서 문서에 실제로 나온 말만 최대 40개 골라 `<용어 풀이>`로 문서 앞에 붙입니다(`EasyTerms`). 처음 119개는 앱 사전(dowadream-fe `easyDoc.ts`)에서 옮겼습니다. 국립국어원 「쉽고 바른 공공언어 쓰기 평가용 용어 목록」(공공데이터포털 15130006, 공공누리 제1유형 출처표시) 1629개를 더했습니다. 건강보험심사평가원 「건강보험 용어사전」(공공데이터포털 15089268, 공공누리 제1유형 출처표시)의 쉬운 용어와 풀이를 바탕으로 어르신 문서에 나올 만한 의료·건강보험 용어 46개를 쉬운 말로 다듬어 더했습니다(원본: `eval/document-ai/sources/hira-terms-15089268.csv`, UTF-8로 바꿈). 채점(12/4)에서 풀이가 오히려 어색했던 신분증·혈압·혈당·수치·신청은 뺐고, 풀이는 원래 말을 대신하지 말고 병·검사·서류 이름은 남기도록 안내합니다. 줄을 더하면 다음 배포부터 반영됩니다.

## 채점 (`eval/document-ai`)

맥미니에서 서버와 같은 지시문·설정으로 Ollama를 불러 시험 문서를 채점합니다. 파이썬 기본 모듈만 씁니다.

```bash
cd eval/document-ai
python3 run_eval.py                 # 용어 사전 없이 vs 넣고, 둘 다
python3 run_eval.py --limit 3       # 빨리 확인
```

- `testset.jsonl`: 실제 문서가 아니라 병원 안내·고지서·복지 안내·의심 문자·흐린 사진 양식을 본떠 만든 예시 32건(`make_testset.py`). 문서마다 답에 꼭 남아야 할 사실(날짜·금액·전화·할 일)을 적어 두었습니다. 개인정보를 지운 실제 안내문을 같은 모양으로 더하면 됩니다.
- 점수: 핵심 사실 지킨 비율, 문서 통과(사실 전부 + 지어낸 숫자 0), 남은 어려운 말, 한 문장 평균 글자 수, 걸린 시간. 뜻이 맞는지는 `results/<시각>/report.md`의 답을 사람이 읽고 확인합니다.

## 튜닝

1. **지금 바로 (코드 한 곳)**: `SYSTEM_PROMPT` 문장, `OLLAMA_MODEL`, 온도(`options.temperature`). 바꾸면 위 "확인" 예시와 실제 안내문 몇 장으로 다시 봅니다.
2. **파인튜닝 (계획)**: 개인정보를 지운 실제 안내문 → 쉬운 글 쌍을 팀이 직접 모아(서버는 글자를 저장하지 않으므로 자동으로 모이지 않음) LoRA로 학습하고, 결과를 Ollama 모델로 만들어 `OLLAMA_MODEL`에 넣습니다. 맥에서 학습할 도구(예: mlx-lm)가 Gemma 4를 지원하는지는 **해 보기 전에 확인이 필요합니다.**
