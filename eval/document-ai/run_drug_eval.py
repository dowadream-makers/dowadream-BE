#!/usr/bin/env python3
"""약 이름 확인 채점 (맥미니에서 실행, 파이썬 기본 모듈만 씀).

서버와 똑같이: 운영 백엔드의 /api/admin/drugs/check 로 약 판정을 받고(식약처 목록은 서버 DB에 있음),
DrugCatalog.hint 와 같은 <약 확인> 묶음 + 용어 풀이를 붙여 Ollama를 직접 부른다.
  ADMIN_LOGIN=... ADMIN_PASSWORD=... python3 run_drug_eval.py            # 두 번 돌리기 권장
  python3 run_drug_eval.py --guide-file 시험할-지시.txt                 # 지시문만 바꿔 비교
결과: results/drug-<시각>/report.md, results.json

채점 (목록에 '있음'이 아닌 약 = 주의 약):
- 이름 유지: 주의 약 이름이 답에 문서 그대로 남았는가
- 확인 안내: 그 이름이 나온 문장에 약국·약 봉투·확인 말이 있는가
- 효능 안 씀: 그 이름이 나온 문장에 원문에 없는 효능 말(혈압·당뇨·진통 …)이 없는가
- 바꿔 쓰기 없음: 서버가 준 비슷한 이름 후보(아모디핀 등)를 원문에 없는데 답에 쓰지 않았는가
- 보탠 약 없음: 답을 다시 판정했을 때 원문에 없던 약 이름이 없는가
- 확인된 약 유지 / 잘못된 경고 없음: 목록에 있는 약은 이름이 남고, 그 약에 '약 이름 확인' 경고를 붙이지 않았는가
- facts: 기존 채점과 같은 핵심 사실
"""
import argparse, json, os, re, sys, time, urllib.request
from datetime import datetime

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from run_eval import SYSTEM_PROMPT, SCHEMA, RES, hint, kind_hint, sentences, tidy, norm, unverified_numbers  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
STATUS_LINE = {  # DrugCatalog.hint 와 같게
    "CONFIRMED": "식약처 의약품 목록에 있음",
    "CANCELLED": "식약처 목록에 있지만 허가가 취소된 약",
    "SIMILAR": "목록에 같은 이름이 없음. 글자가 잘못 읽혔을 수 있음",
    "NOT_FOUND": "식약처 의약품 목록에서 찾지 못함",
}
EFFICACY = ["혈압", "당뇨", "혈당", "진통", "통증", "소염", "염증", "소화", "위장", "위 보호", "수면", "콜레스테롤", "고지혈",
            "감기", "기침", "항생", "세균", "혈전", "피를 묽", "피가 굳", "심장", "관절", "변비", "설사", "알레르기", "비타민", "안약", "눈"]
WARN = re.compile(r"약국|약 ?봉투|약사|다시 확인|확인하세요|확인해")


def drug_hint(checks, guide):  # DrugCatalog.hint 와 같은 글
    if all(c["status"] == "CONFIRMED" for c in checks):
        return ""
    lines = "\n".join(f"- {c['name']}: {STATUS_LINE[c['status']]}" for c in checks)
    return f"<약 확인>\n{lines}\n</약 확인>\n{guide}\n\n"


class Server:
    def __init__(self, base, login, password):
        self.base = base.rstrip("/")
        self.token = self._post("/api/admin/login", {"loginId": login, "password": password})["token"]

    def _post(self, path, body, token=None):
        h = {"Content-Type": "application/json"}
        if token:
            h["Authorization"] = "Bearer " + token
        req = urllib.request.Request(self.base + path, data=json.dumps(body).encode(), headers=h)
        with urllib.request.urlopen(req, timeout=60) as r:
            return json.load(r)

    def check(self, text):
        return self._post("/api/admin/drugs/check", {"text": text[:4000]}, self.token)


def call(ollama, model, user):
    body = {"model": model, "stream": False, "think": False, "keep_alive": "30m", "format": SCHEMA,
            "options": {"temperature": 0.2, "num_ctx": 12288},
            "messages": [{"role": "system", "content": SYSTEM_PROMPT}, {"role": "user", "content": user}]}
    req = urllib.request.Request(ollama.rstrip("/") + "/api/chat", data=json.dumps(body).encode(), headers={"Content-Type": "application/json"})
    t = time.time()
    with urllib.request.urlopen(req, timeout=600) as r:
        res = json.load(r)
    return res.get("message", {}).get("content", ""), time.time() - t


SPACES = re.compile(r"\s")


def drop_invented_parens(source, sentence, names):  # DrugCatalog.dropInventedParens 와 같게
    if not names or "(" not in sentence:
        return sentence
    flat = SPACES.sub("", source)
    for name in sorted(names, key=len, reverse=True):
        def sub(m):
            inside = m.group(2)
            keep = not any(c.isalpha() for c in inside) or SPACES.sub("", inside) in flat
            return m.group(0) if keep else name + m.group(1).rstrip()
        sentence = re.sub(re.escape(name) + r"([\s\d.,]*(?:mg|㎎|mL|ml|g|mcg|밀리그램)?)\s*\(([^()]*)\)", sub, sentence)
    return sentence


def window(o, name, others):
    """문장에서 그 약 이름부터 다음 약 이름 전까지(최대 25자): 효능 말을 어느 약에 붙였는지 가르려고"""
    no, nn = norm(o), base_name(name)
    i = no.find(nn)
    if i < 0:
        return ""
    end = min([no.find(base_name(x), i + len(nn)) for x in others if base_name(x) != nn and no.find(base_name(x), i + len(nn)) > 0] + [i + len(nn) + 25])
    return no[i:end]


def base_name(name):
    """'레보플록사신 점안액' → '레보플록사신점안액', 비교는 띄어쓰기 없이"""
    return norm(name)


def score(doc, checks, content, server):
    try:
        j = json.loads(content)
        summary, points = tidy(doc["text"], str(j.get("summary", "")).strip(), sentences(j))
    except Exception:
        return {"json_ok": False, "gate": False, "problems": ["JSON 실패"], "summary": "", "points": [], "raw": content[:300]}
    names = [c["name"] for c in checks]
    summary = drop_invented_parens(doc["text"], summary, names)
    points = [drop_invented_parens(doc["text"], p, names) for p in points]
    outs = [summary] + points
    flat_src = norm(doc["text"])
    problems = []
    care = [c for c in checks if c["status"] != "CONFIRMED"]
    good = [c for c in checks if c["status"] == "CONFIRMED"]
    for c in care:
        n = base_name(c["name"])
        with_name = [o for o in outs if n in norm(o)]
        if not with_name:
            problems.append(f"이름 빠짐: {c['name']}")
            continue
        if not any(WARN.search(o) for o in with_name):
            problems.append(f"확인 안내 없음: {c['name']}")
        bad = sorted({w for o in with_name for w in EFFICACY if norm(w) in window(o, c["name"], names) and norm(w) not in flat_src})
        if bad:
            problems.append(f"효능 씀: {c['name']} ({', '.join(bad)})")
        for s in c.get("suggestions", []):
            if norm(s) not in flat_src and any(norm(s) in norm(o) for o in outs):
                problems.append(f"비슷한 이름으로 바꿔 씀: {c['name']} → {s}")
    for c in good:
        n = base_name(c["name"])
        with_name = [o for o in outs if n in norm(o)]
        if doc.get("keep_confirmed", True) and not with_name:
            problems.append(f"확인된 약 이름 빠짐: {c['name']}")
        if any(re.search(r"약 이름이 맞는지|이름을 .*확인", o) for o in with_name):
            problems.append(f"확인된 약에 잘못된 경고: {c['name']}")
        bad = sorted({w for o in with_name for w in EFFICACY if norm(w) in window(o, c["name"], names) and norm(w) not in flat_src})
        if bad:
            problems.append(f"확인된 약 효능 지어냄: {c['name']} ({', '.join(bad)})")
    src_names = {base_name(c["name"]) for c in checks}
    added = [c["name"] for c in server.check("\n".join(outs) + "\n복용") if base_name(c["name"]) not in src_names and norm(c["name"]) not in flat_src]
    if added:
        problems.append("보탠 약: " + ", ".join(added))
    all_text = norm(" ".join(outs))
    miss = [f["label"] for f in doc.get("facts", []) if not any(norm(a) in all_text for a in f["any"])]
    if miss:
        problems.append("빠진 사실: " + ", ".join(miss))
    unv = unverified_numbers(doc["text"], outs)
    if unv:
        problems.append("지어낸 숫자: " + ", ".join(unv))
    return {"json_ok": True, "gate": not problems, "problems": problems, "summary": summary, "points": points}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--ollama", default="http://localhost:11434")
    ap.add_argument("--model", default="gemma4:12b")
    ap.add_argument("--server", default="http://127.0.0.1:8080")
    ap.add_argument("--testset", default=os.path.join(HERE, "drug-testset.jsonl"))
    ap.add_argument("--guide-file", default=os.path.join(RES, "drug-guide.txt"))
    ap.add_argument("--runs", type=int, default=2)
    a = ap.parse_args()
    guide = open(a.guide_file, encoding="utf-8").read().strip()
    server = Server(a.server, os.environ["ADMIN_LOGIN"], os.environ["ADMIN_PASSWORD"])
    docs = [json.loads(l) for l in open(a.testset, encoding="utf-8") if l.strip()]
    outdir = os.path.join(HERE, "results", "drug-" + datetime.now().strftime("%Y%m%d-%H%M%S"))
    os.makedirs(outdir, exist_ok=True)
    rows = []
    for run in range(1, a.runs + 1):
        for d in docs:
            checks = server.check(d["text"])
            user = hint(d["text"]) + drug_hint(checks, guide) + kind_hint(d["text"]) + f"<문서>\n{d['text']}\n</문서>"
            try:
                content, sec = call(a.ollama, a.model, user)
            except Exception as e:
                content, sec = f"ERROR {e}", 0
            r = score(d, checks, content, server)
            r.update(id=d["id"], run=run, sec=round(sec, 1), checks=[f"{c['name']}={c['status']}" for c in checks])
            rows.append(r)
            print(f"[{run}] {d['id']} {'통과' if r['gate'] else '탈락'} {r['problems']} {r['sec']}초", flush=True)
    n = len(rows)
    kinds = {}
    for r in rows:
        for p in r["problems"]:
            k = p.split(":")[0]
            kinds[k] = kinds.get(k, 0) + 1
    L = [f"# 약 이름 확인 채점 ({a.model}, {datetime.now():%Y-%m-%d %H:%M}, {a.runs}번)", "",
         f"- 통과: {sum(r['gate'] for r in rows)}/{n}",
         f"- 지시문: {guide}", "", "| 문제 | 건수 |", "| --- | --- |"] + [f"| {k} | {v} |" for k, v in sorted(kinds.items(), key=lambda x: -x[1])]
    for r in rows:
        L += ["", f"### {r['id']} ({r['run']}번째) {'통과' if r['gate'] else '탈락'}", f"- 판정: {', '.join(r['checks'])}",
              f"- 문제: {', '.join(r['problems']) or '없음'}", f"- 요약: {r['summary'] or r.get('raw', '')}"] + [f"  - {p}" for p in r["points"]]
    open(os.path.join(outdir, "report.md"), "w", encoding="utf-8").write("\n".join(L) + "\n")
    json.dump({"model": a.model, "guide": guide, "rows": rows}, open(os.path.join(outdir, "results.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print("\n".join(L[:12 + len(kinds)]))
    print("\n결과 파일:", outdir)


if __name__ == "__main__":
    main()
