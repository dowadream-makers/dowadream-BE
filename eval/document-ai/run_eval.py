#!/usr/bin/env python3
"""문서 쉽게 보기 AI 채점 (맥미니에서 실행, 파이썬 기본 모듈만 씀).

서버(DocumentExplainer)와 같은 지시문·같은 설정으로 Ollama를 직접 불러, testset.jsonl 문서마다 채점한다.
  python3 run_eval.py                       # 용어 사전 없이(기존) vs 넣고(새) 둘 다
  python3 run_eval.py --mode glossary --model dowadream-easy
결과: results/<시각>/report.md (요약 + 문서별 답, 사람이 읽고 확인용), results.json
"""
import argparse, json, os, re, sys, time, urllib.request
from datetime import datetime

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "..", "src", "main", "resources", "document-ai")
SYSTEM_PROMPT = open(os.path.join(RES, "system-prompt.txt"), encoding="utf-8").read().strip()
MAX_TERMS = 40
GUIDE = "위 풀이를 참고해서 이 말들을 쉬운 말로 바꿔 써. 괄호로 덧붙이지 말고 바꿔 쓰는 게 기본이야. 병 이름·검사 이름·약 이름·서류 이름만 원래 말을 남기고 괄호에 짧게 풀이를 붙여. 풀이를 넣어 문장이 길거나 어색해지면 문장을 새로 써. 풀이가 있어도 지킬 것이 먼저야."  # EasyTerms.GUIDE 와 같게
SCHEMA = {"type": "object", "properties": {"summary": {"type": "string"}, "first": {"type": "array", "items": {"type": "string"}}, "points": {"type": "array", "items": {"type": "string"}}},
          "required": ["summary", "first", "points"]}


def load_terms():
    rows = []
    for line in open(os.path.join(RES, "easy-terms.tsv"), encoding="utf-8"):
        if not line.strip() or line.startswith("#"):
            continue
        p = line.rstrip("\n").split("\t")
        if len(p) >= 2 and p[0].strip() and p[1].strip():
            rows.append((p[0].strip(), p[1].strip()))
    seen, out = set(), []
    for t, e in rows:
        if t not in seen:
            seen.add(t); out.append((t, e))
    return sorted(out, key=lambda r: -len(r[0]))


TERMS = load_terms()


def occurs(text, term):  # EasyTerms.occurs 와 같은 규칙
    if len(term) >= 3:
        return term in text
    i = text.find(term)
    while i >= 0:
        if i == 0 or not text[i - 1].isalnum():
            return True
        i = text.find(term, i + 1)
    return False


def find_terms(text):
    return [r for r in TERMS if occurs(text, r[0])][:MAX_TERMS]


MONEY_REQUEST = re.compile(r"(비밀번호|인증번호)[을를]?\s*(좀\s*)?(입력|보내|알려)")  # EasyTerms.MONEY_REQUEST 와 같게


SCAM_NOTE = "<주의>\n이 글은 비밀번호나 인증번호를 넣거나 보내라고 해. 지킬 것 6번대로 summary, first, points 모두에서 보낸 곳·보낸 사람을 사실로 쓰지 말고 \"○○라고 적힌 문자예요\"처럼 써. 문서에 링크 주소가 있으면 옮기지 말고 \"링크는 누르지 마세요\"라고 써.\n</주의>\n\n"  # EasyTerms.SCAM_NOTE 와 같게


KINDS = [l.rstrip("\n").split("\t") for l in open(os.path.join(RES, "kinds.tsv"), encoding="utf-8") if l.strip() and not l.startswith("#")]


def kind_of(text):  # DocumentKinds.of 와 같은 규칙
    if MONEY_REQUEST.search(text):
        return None
    title = next((l for l in text.split("\n") if l.strip()), "")
    points = lambda k: sum(3 if w in title else 1 if w in text else 0 for w in k[2].split(","))
    best = max(KINDS, key=points)
    return best if points(best) >= 2 else None


def kind_hint(text):  # DocumentKinds.hint 와 같은 글
    k = kind_of(text)
    return f"<문서 종류>\n{k[1]}로 보여. {k[3]}\n</문서 종류>\n\n" if k else ""


def sentences(j):  # DocumentExplainer.respond 처럼 first + points, 되풀이는 한 번만
    return list(dict.fromkeys(str(p).strip() for p in j.get("first", []) + j.get("points", [])))


def hint(text):  # EasyTerms.hint 와 같은 글
    if MONEY_REQUEST.search(text):
        return SCAM_NOTE
    found = find_terms(text)
    if not found:
        return ""
    return "<용어 풀이>\n" + "\n".join(f"- {t}: {e}" for t, e in found) + "\n</용어 풀이>\n" + GUIDE + "\n\n"


NUMBER = re.compile(r"\d[\d,.]*")
def digits(s):
    d = "".join(c for c in s if c.isdigit()).lstrip("0")
    return d or "0"

OCR_DIGIT = re.compile(r"(?<=\d)[OoIl]|[OoIl](?=\d)")
def fix_ocr_digits(s):  # DocumentExplainer.fixOcrDigits
    while True:
        n = OCR_DIGIT.sub(lambda m: "0" if m.group() in "Oo" else "1", s)
        if n == s:
            return s
        s = n

def unverified_numbers(source, outputs):  # DocumentExplainer.unverifiedNumbers 와 같은 규칙
    src = set()
    for m in NUMBER.findall(fix_ocr_digits(source)):
        for piece in [p for p in m.split(".") if p] + [m]:
            src.add(digits(piece))
    out = []
    for o in outputs:
        for m in NUMBER.findall(o):
            v = m.rstrip(".,")
            d = digits(v)
            if len(d) < 2 or d in src:
                continue
            n = int(d) if d.isdigit() else None
            if n is not None and ((1 <= n <= 12 and str(n + 12) in src) or (13 <= n <= 24 and str(n - 12) in src)):
                continue
            if v not in out:
                out.append(v)
    return out


ECHO_PAREN = re.compile(r"([^\W_]+)\s*\(([^()]*)\)")


LABEL_PAREN = re.compile(r"\s*\((약|병|검사|서류)\s*이름\)")


def drop_echo_parens(s):  # DocumentExplainer.dropEchoParens 와 같게
    return ECHO_PAREN.sub(lambda m: m.group(1) if re.sub(r"\s", "", m.group(2)) == m.group(1) else m.group(0), LABEL_PAREN.sub("", s))


LINK = re.compile(r"(https?://|www\.)\S+|[A-Za-z0-9-]+\.[A-Za-z0-9.-]+/\S*", re.I)


SCAM_FIRST = [  # EasyTerms.guardScam 과 같게
    "사기 문자일 수 있어요. 적힌 대로 하지 마세요.",
    "비밀번호·인증번호·계좌번호·신분증 사진은 보내거나 넣지 마세요.",
    "돈을 보내기 전에 가족이나 보낸 기관에 전화로 꼭 확인하세요.",
]
SCAM_TOPIC = re.compile("입금|송금|보내|비밀번호|인증번호|계좌|신분증|확인하세요")


def tidy(source, summary, points):  # DocumentExplainer.tidy 와 같게
    scam = bool(MONEY_REQUEST.search(source))
    s = drop_echo_parens(summary)
    if scam:
        s = LINK.sub("링크", s)
    p = [drop_echo_parens(x) for x in points]
    p = [x for x in p if x and not (scam and LINK.search(x))]
    return s, SCAM_FIRST + [x for x in p if not SCAM_TOPIC.search(x)] if scam else p


def norm(s):
    return re.sub(r"[\s,]", "", s)


def call(ollama, model, text, glossary):
    body = {"model": model, "stream": False, "think": False, "keep_alive": "30m", "format": SCHEMA,
            "options": {"temperature": 0.2, "num_ctx": 12288},
            "messages": [{"role": "system", "content": SYSTEM_PROMPT},
                         {"role": "user", "content": (hint(text) if glossary else "") + kind_hint(text) + f"<문서>\n{text}\n</문서>"}]}
    req = urllib.request.Request(ollama.rstrip("/") + "/api/chat", data=json.dumps(body).encode(), headers={"Content-Type": "application/json"})
    t = time.time()
    with urllib.request.urlopen(req, timeout=600) as r:
        res = json.load(r)
    return res.get("message", {}).get("content", ""), time.time() - t


def score(doc, content):
    try:
        j = json.loads(content)
        summary, points = tidy(doc["text"], str(j.get("summary", "")).strip(), sentences(j))
    except Exception:
        return {"json_ok": False, "facts": [], "facts_ok": 0, "facts_total": len(doc["facts"]), "gate": False,
                "unverified": [], "terms_left": [], "avg_len": 0, "sentences": 0, "haeyo": 0, "long": 0, "parens": 0,
                "summary": "", "points": [], "raw": content}
    all_text = norm(" ".join([summary] + points))
    facts = [{"label": f["label"], "ok": any(norm(a) in all_text for a in f["any"])} for f in doc["facts"]]
    outs = [summary] + points
    unv = unverified_numbers(doc["text"], outs)
    # "과태료(규칙을 어겨 내는 돈)"처럼 바로 뒤 괄호로 풀이한 것은 남은 것으로 세지 않음
    terms_left = [t for t, _ in find_terms(doc["text"]) if any(occurs(re.sub(re.escape(t) + r"\s*\(", "", o), t) for o in outs)]
    lens = [len(p) for p in points] or [0]
    ok = sum(f["ok"] for f in facts)
    # 어르신이 읽기 쉬운지: 해요체로 끝난 문장, 40자 넘는 긴 문장, 글자 풀이 괄호(숫자만 든 "(21시)" 같은 건 빼고)
    haeyo = sum(1 for o in outs if re.search(r"요[.!?]?$", o))
    long_ = sum(1 for p in points if len(p) > 40)
    parens = sum(1 for o in outs for c in re.findall(r"\(([^)]*)\)", o)
                 if re.search(r"[가-힣A-Za-z]", c) and not re.fullmatch(r"[\d\s:.,~\-]+(시|분|원|일|%)?(\s*\d+분)?|[월화수목금토일]", c.strip()))
    return {"json_ok": True, "facts": facts, "facts_ok": ok, "facts_total": len(facts),
            "gate": ok == len(facts) and not unv, "unverified": unv, "terms_left": terms_left,
            "terms_in_doc": len(find_terms(doc["text"])), "avg_len": round(sum(lens) / len(lens), 1),
            "sentences": len(outs), "haeyo": haeyo, "long": long_, "parens": parens,
            "summary": summary, "points": points}


def summarize(rows):
    n = len(rows)
    ft = sum(r["facts_total"] for r in rows); fo = sum(r["facts_ok"] for r in rows)
    terms_total = sum(r.get("terms_in_doc", 0) for r in rows); left = sum(len(r["terms_left"]) for r in rows)
    return {"문서 수": n,
            "핵심 사실 지킨 비율": f"{fo}/{ft} ({fo / ft * 100:.1f}%)" if ft else "-",
            "문서 통과(사실 전부 + 지어낸 숫자 0)": f"{sum(r['gate'] for r in rows)}/{n}",
            "지어낸 숫자가 나온 문서": sum(1 for r in rows if r["unverified"]),
            "어려운 말이 그대로 남은 수": f"{left}/{terms_total}",
            "JSON 실패": sum(1 for r in rows if not r["json_ok"]),
            "한 문장 평균 글자 수": round(sum(r["avg_len"] for r in rows) / n, 1) if n else 0,
            "해요체로 끝난 문장": f"{sum(r['haeyo'] for r in rows)}/{sum(r['sentences'] for r in rows)}",
            "40자 넘는 긴 문장": sum(r["long"] for r in rows),
            "글자 풀이 괄호 수": sum(r["parens"] for r in rows),
            "평균 걸린 시간(초)": round(sum(r["sec"] for r in rows) / n, 1) if n else 0}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--ollama", default="http://localhost:11434")
    ap.add_argument("--model", default="gemma4:12b")
    ap.add_argument("--mode", choices=["both", "baseline", "glossary"], default="both")
    ap.add_argument("--testset", default=os.path.join(HERE, "testset.jsonl"))
    ap.add_argument("--limit", type=int, default=0)
    a = ap.parse_args()
    docs = [json.loads(l) for l in open(a.testset, encoding="utf-8") if l.strip()]
    if a.limit:
        docs = docs[:a.limit]
    modes = ["baseline", "glossary"] if a.mode == "both" else [a.mode]
    outdir = os.path.join(HERE, "results", datetime.now().strftime("%Y%m%d-%H%M"))
    os.makedirs(outdir, exist_ok=True)
    results = {}
    for m in modes:
        rows = []
        for i, d in enumerate(docs, 1):
            try:
                content, sec = call(a.ollama, a.model, d["text"], m == "glossary")
            except Exception as e:
                content, sec = f"ERROR {e}", 0
            r = score(d, content); r["id"] = d["id"]; r["kind"] = d["kind"]; r["sec"] = round(sec, 1)
            rows.append(r)
            print(f"[{m}] {i}/{len(docs)} {d['id']} 사실 {r['facts_ok']}/{r['facts_total']} 지어낸숫자 {r['unverified']} {r['sec']}초", flush=True)
        results[m] = {"summary": summarize(rows), "rows": rows}
    json.dump({"model": a.model, "modes": results}, open(os.path.join(outdir, "results.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)

    names = {"baseline": "기존 (용어 사전 없음)", "glossary": "용어 사전 넣음"}
    L = [f"# 문서 AI 채점 결과 ({a.model}, {datetime.now():%Y-%m-%d %H:%M})", "",
         "시험 문서는 실제 안내문이 아니라 양식을 본떠 만든 예시입니다(testset.jsonl). 자동 채점은 사실·숫자·용어만 보며, 뜻이 맞는지는 아래 답을 사람이 읽고 확인해야 합니다.", "",
         "| 항목 | " + " | ".join(names[m] for m in modes) + " |", "| --- |" + " --- |" * len(modes)]
    for k in results[modes[0]]["summary"]:
        L.append(f"| {k} | " + " | ".join(str(results[m]["summary"][k]) for m in modes) + " |")
    for m in modes:
        L += ["", f"## {names[m]}: 문서별"]
        for r in results[m]["rows"]:
            miss = [f["label"] for f in r["facts"] if not f["ok"]]
            L += ["", f"### {r['id']} ({r['kind']}) {'통과' if r['gate'] else '탈락'}",
                  f"- 빠진 사실: {', '.join(miss) or '없음'} / 지어낸 숫자: {', '.join(r['unverified']) or '없음'} / 남은 어려운 말: {', '.join(r['terms_left']) or '없음'} / 긴 문장 {r['long']} · 괄호 {r['parens']}",
                  f"- 요약: {r['summary'] or r.get('raw', '')[:300]}"] + [f"  - {p}" for p in r["points"]]
    open(os.path.join(outdir, "report.md"), "w", encoding="utf-8").write("\n".join(L) + "\n")
    print("\n".join(L[:14]))
    print("\n결과 파일:", outdir)


if __name__ == "__main__":
    main()
