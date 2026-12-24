#!/usr/bin/env python3
"""문서 사진 풀이 속도·정확도 채점 (맥미니에서 실행, 파이썬 기본 모듈만 씀).

images/<id>.jpg(make_images.py로 만든 본뜬 사진)를 Ollama에 직접 보내, 방식(pipeline)마다
'첫 글자가 보일 때까지', '요약이 시작될 때까지', '끝날 때까지' 시간과 채점 점수를 잰다.

방식 (--pipeline, 여러 번 줄 수 있음. 모델 이름에 ':'가 있어 '|'로 나눔):
  one|모델                 지금 운영 방식: 한 번 불러 옮겨 적기(text)+요약(summary)+요점(points)
  two|읽기모델|요약모델     1단계 사진 글자만 옮겨 적기 → 2단계 그 글자로 글자 방식(용어 풀이·약 확인 포함) 요약
  route|작은모델|큰모델|글자수   1단계는 작은 모델이 옮겨 적고, 글자가 '글자수'를 넘거나 약 이름이 있으면 큰 모델, 아니면 작은 모델이 요약

  python3 run_image_eval.py --pipeline 'one|gemma4:12b' --pipeline 'route|gemma4:e4b|gemma4:12b|300' --runs 2
  ADMIN_LOGIN=... ADMIN_PASSWORD=... 를 주면 약 확인(운영 서버 /api/admin/drugs/check)을 서버와 같게 넣고 약 문서도 채점한다.
결과: results/image-<시각>/report.md, results.json
"""
import argparse, json, os, re, sys, time, urllib.request, base64
from datetime import datetime

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from run_eval import SYSTEM_PROMPT, SCHEMA, RES, hint, kind_hint, score as score_doc  # noqa: E402

IMAGE_INSTRUCTION = ("첨부한 사진이 <문서>야. 먼저 사진 속 글자를 보이는 그대로 text에 옮겨 적어(고치거나 보태지 말고, 안 보이는 글자는 빼). "
                     "그다음 그 글자만 보고 위 규칙대로 summary와 points를 써. points는 꼭 필요한 것만 5개 이하로 짧게 써.")  # DocumentExplainer.IMAGE_INSTRUCTION
IMAGE_SCHEMA = {"type": "object", "properties": {"text": {"type": "string"}, "summary": {"type": "string"},
                "points": {"type": "array", "items": {"type": "string"}}}, "required": ["text", "summary", "points"]}
READ_SYSTEM = "너는 문서 사진 속 글자를 그대로 옮겨 적는 도구야. 고치거나 보태거나 요약하지 마."
READ_INSTRUCTION = "사진 속 글자를 위에서 아래로 보이는 그대로 text에 옮겨 적어. 줄은 바꿔 쓰고, 안 보이는 글자는 빼."
READ_SCHEMA = {"type": "object", "properties": {"text": {"type": "string"}}, "required": ["text"]}
DRUG_CONTEXT = re.compile(r"복용|처방|약국|약 ?봉투|투약|\d\s*(mg|㎎|밀리그램)|정\s*\d|캡슐|점안액|시럽")


def stream_chat(ollama, model, system, user, image, schema, num_ctx=12288):
    msgs = ([{"role": "system", "content": system}] if system else []) + [dict({"role": "user", "content": user}, **({"images": [image]} if image else {}))]
    body = {"model": model, "stream": True, "think": False, "keep_alive": "30m", "format": schema,
            "options": {"temperature": 0.2, "num_predict": 1500, "num_ctx": num_ctx}, "messages": msgs}
    req = urllib.request.Request(ollama.rstrip("/") + "/api/chat", data=json.dumps(body).encode(), headers={"Content-Type": "application/json"})
    t0 = time.time(); first = None; summary_at = None; out = ""; final = {}
    with urllib.request.urlopen(req, timeout=600) as r:
        for line in r:
            if not line.strip():
                continue
            j = json.loads(line)
            piece = j.get("message", {}).get("content", "")
            if piece:
                if first is None:
                    first = time.time() - t0
                out += piece
                if summary_at is None and '"summary"' in out:
                    summary_at = time.time() - t0
            if j.get("done"):
                final = j
    total = time.time() - t0
    ec, ed = final.get("eval_count", 0), final.get("eval_duration", 0) or 1
    return out, {"first": first or total, "summary_at": summary_at, "total": total, "tokens": ec,
                 "tok_per_sec": round(ec / (ed / 1e9), 1), "prompt_sec": round(final.get("prompt_eval_duration", 0) / 1e9, 1)}


def cer(truth, got):
    a, b = re.sub(r"\s", "", truth), re.sub(r"\s", "", got)
    if not a:
        return 0.0
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        cur = [i] + [0] * len(b)
        for j, cb in enumerate(b, 1):
            cur[j] = min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (ca != cb))
        prev = cur
    return prev[-1] / len(a)


def run_one(a, kind, models, doc, image, server, guide):
    """한 문서를 한 방식으로. 화면에 보이는 시간: first(읽은 글자가 보이기 시작), summary_at(요약이 나오기 시작), total"""
    if kind == "one":
        out, m = stream_chat(a.ollama, models[0], SYSTEM_PROMPT, IMAGE_INSTRUCTION, image, IMAGE_SCHEMA)
        try:
            text = json.loads(out).get("text", "")
        except Exception:
            text = ""
        return out, text, {"first": m["first"], "summary_at": m["summary_at"] or m["total"], "total": m["total"],
                           "tok_per_sec": m["tok_per_sec"], "prompt_sec": m["prompt_sec"], "summary_model": models[0]}
    reader = models[0]
    r_out, rm = stream_chat(a.ollama, reader, READ_SYSTEM, READ_INSTRUCTION, image, READ_SCHEMA, num_ctx=4096)
    try:
        text = json.loads(r_out).get("text", "").strip()
    except Exception:
        text = ""
    checks = server.check(text) if (server and text) else []
    if kind == "two":
        writer = models[1]
    else:
        big = len(text) > int(models[2]) or bool(checks) or (server is None and DRUG_CONTEXT.search(text))
        writer = models[1] if big else models[0]
    from run_drug_eval import drug_hint
    user = hint(text) + (drug_hint(checks, guide) if checks else "") + kind_hint(text) + f"<문서>\n{text}\n</문서>"
    s_out, sm = stream_chat(a.ollama, writer, SYSTEM_PROMPT, user, None, SCHEMA)
    return s_out, text, {"first": rm["first"], "read_done": rm["total"], "summary_at": rm["total"] + sm["first"],
                         "total": rm["total"] + sm["total"], "tok_per_sec": rm["tok_per_sec"], "sum_tok_per_sec": sm["tok_per_sec"],
                         "prompt_sec": rm["prompt_sec"], "summary_model": writer}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--ollama", default="http://localhost:11434")
    ap.add_argument("--server", default="http://127.0.0.1:8080")
    ap.add_argument("--pipeline", action="append", required=True)
    ap.add_argument("--runs", type=int, default=1)
    ap.add_argument("--only", default="", help="쉼표로 나눈 문서 id만 (예: hosp-01,long-02)")
    ap.add_argument("--no-drug", action="store_true", help="약 시험 문서 빼기")
    a = ap.parse_args()

    server = None
    if os.environ.get("ADMIN_LOGIN"):
        from run_drug_eval import Server
        server = Server(a.server, os.environ["ADMIN_LOGIN"], os.environ["ADMIN_PASSWORD"])
    guide = open(os.path.join(RES, "drug-guide.txt"), encoding="utf-8").read().strip()
    docs = [json.loads(l) for l in open(os.path.join(HERE, "testset.jsonl"), encoding="utf-8") if l.strip()]
    if server and not a.no_drug:
        docs += [dict(json.loads(l), drug=True) for l in open(os.path.join(HERE, "drug-testset.jsonl"), encoding="utf-8") if l.strip()]
    if a.only:
        keep = set(a.only.split(","))
        docs = [d for d in docs if d["id"] in keep]

    outdir = os.path.join(HERE, "results", "image-" + datetime.now().strftime("%Y%m%d-%H%M%S"))
    os.makedirs(outdir, exist_ok=True)
    results = {}
    for p in a.pipeline:
        kind, *models = p.split("|")
        for mdl in set(models[:2]):  # 처음 불러오는 시간이 첫 문서에 섞이지 않게 미리 깨움
            stream_chat(a.ollama, mdl, None, "안녕", None, READ_SCHEMA, num_ctx=4096)
        rows = []
        for run in range(1, a.runs + 1):
            for d in docs:
                image = base64.b64encode(open(os.path.join(HERE, "images", d["id"] + ".jpg"), "rb").read()).decode()
                try:
                    content, text, m = run_one(a, kind, models, d, image, server, guide)
                except Exception as e:
                    content, text, m = f"ERROR {e}", "", {"first": 0, "summary_at": 0, "total": 0, "tok_per_sec": 0, "prompt_sec": 0, "summary_model": "-"}
                if d.get("drug"):
                    from run_drug_eval import score as score_drug
                    s = score_drug(d, server.check(d["text"]), content, server)
                    s.update(facts_ok=int(s["gate"]), facts_total=1, unverified=[], ok_label="약 채점 " + ("통과" if s["gate"] else "탈락: " + ", ".join(s["problems"])))
                else:
                    s = score_doc(d, content)
                    s["ok_label"] = f"사실 {s['facts_ok']}/{s['facts_total']} 지어낸숫자 {s['unverified']}"
                s.update(id=d["id"], run=run, cer=round(cer(d["text"], text), 3), **{k: (round(v, 1) if isinstance(v, float) else v) for k, v in m.items()})
                rows.append(s)
                print(f"[{p}] {run}회 {d['id']} {s['ok_label']} 글자오류 {s['cer']:.1%} 첫글자 {s['first']}초 요약시작 {s['summary_at']}초 끝 {s['total']}초 ({s['summary_model']})", flush=True)
        results[p] = rows

    def avg(rows, k):
        v = [r[k] for r in rows if r.get(k) is not None]
        return round(sum(v) / len(v), 1) if v else "-"

    L = [f"# 문서 사진 풀이 속도·정확도 ({datetime.now():%Y-%m-%d %H:%M}, {a.runs}번)", "",
         "사진은 실제 안내문이 아니라 testset 글자를 종이에 찍은 것처럼 그린 예시입니다(make_images.py).", "",
         "| 방식 | 첫 글자(초) | 요약 시작(초) | 끝(초) | 가장 긴 끝(초) | 핵심 사실 | 문서 통과 | 약 문서 통과 | 지어낸 숫자 문서 | 글자 오류 | 읽기 토큰/초 |",
         "| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |"]
    for p, rows in results.items():
        gen = [r for r in rows if "facts" in r]
        drug = [r for r in rows if "problems" in r]
        fo, ft = sum(r["facts_ok"] for r in gen), sum(r["facts_total"] for r in gen)
        L.append(f"| `{p.replace('|', ' / ')}` | {avg(rows, 'first')} | {avg(rows, 'summary_at')} | {avg(rows, 'total')} | {max(r['total'] for r in rows):.1f} | "
                 f"{fo}/{ft} ({fo / max(ft, 1) * 100:.1f}%) | {sum(r['gate'] for r in gen)}/{len(gen)} | {sum(r['gate'] for r in drug)}/{len(drug)} | "
                 f"{sum(1 for r in gen if r['unverified'])} | {avg(rows, 'cer') if rows else '-'} | {avg(rows, 'tok_per_sec')} |")
    for p, rows in results.items():
        L += ["", f"## `{p.replace('|', ' / ')}`: 문서별"]
        for r in rows:
            L += ["", f"### {r['id']} ({r['run']}회) {'통과' if r['gate'] else '탈락'} — {r['ok_label']} · 글자 오류 {r['cer']:.1%} · {r['total']}초 ({r['summary_model']})",
                  f"- 요약: {r.get('summary') or r.get('raw', '')[:300]}"] + [f"  - {x}" for x in r.get("points", [])]
    open(os.path.join(outdir, "report.md"), "w", encoding="utf-8").write("\n".join(L) + "\n")
    json.dump(results, open(os.path.join(outdir, "results.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print("\n".join(L[:6 + len(results)]))
    print("\n결과 파일:", outdir)


if __name__ == "__main__":
    main()
