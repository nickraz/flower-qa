#!/usr/bin/env python3
"""Run all local scenarios through the same HTTP API as the dashboard."""
import argparse
import json
import time
from urllib.request import Request, urlopen
from urllib.error import HTTPError

parser = argparse.ArgumentParser()
parser.add_argument("--port", type=int, default=8080)
parser.add_argument("--seed", type=int, default=172)
args = parser.parse_args()
base = f"http://127.0.0.1:{args.port}"


def call(path, body=None):
    if body is None:
        req = Request(base + path)
    else:
        req = Request(base + path, json.dumps(body).encode(), {"Content-Type": "application/json"})
    with urlopen(req, timeout=5) as response:
        return response.status, json.load(response)


with urlopen(base + "/", timeout=5) as response:
    if response.status != 200 or b"/api/runs" not in response.read():
        raise SystemExit("Панель не открылась")

_, catalog = call("/api/scenarios")
local = [item["id"] for item in catalog if item["target"] == "LOCAL" and not item["sendsOrder"]]
if not local:
    raise SystemExit("Нет локальных сценариев")
for scenario in local:
    status, cfg = call("/api/runs", dict(scenario=scenario, seed=args.seed, realisticDelays=False))
    if status != 202:
        raise SystemExit(f"Ожидался HTTP 202, получен {status}")
    start = time.monotonic()
    while time.monotonic() - start < 120:
        run = next(r for r in call("/api/runs")[1] if r["id"] == cfg["id"])
        if run["status"] in ("PASSED", "FAILED"):
            break
        time.sleep(0.35)
    else:
        raise SystemExit(f"{scenario}: не завершился за 120 секунд")
    print(f"{scenario} / seed {run['seed']}: {run['status']}")
    for event in run["events"]:
        print("  " + event["message"])
    if run["status"] != "PASSED":
        raise SystemExit(1)
    time.sleep(0.25)

try:
    call("/api/runs", dict(scenario="!invalid!", seed=args.seed))
except HTTPError as exc:
    if exc.code != 400:
        raise
else:
    raise SystemExit("Неизвестный сценарий не был отклонён")
