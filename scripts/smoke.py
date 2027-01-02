#!/usr/bin/env python3
"""Check the panel and LIVE catalog without starting any scenarios."""
import argparse
import json
from urllib.request import urlopen

parser = argparse.ArgumentParser()
parser.add_argument("--port", type=int, default=8080)
args = parser.parse_args()
base = f"http://127.0.0.1:{args.port}"

with urlopen(base + "/", timeout=5) as response:
    if response.status != 200 or b"/api/runs" not in response.read():
        raise SystemExit("Панель не открылась")

with urlopen(base + "/api/scenarios", timeout=5) as response:
    catalog = json.load(response)
if not catalog or any(item["target"] != "LIVE" for item in catalog):
    raise SystemExit("Ожидался непустой каталог только с LIVE-сценариями")
if len({item["id"] for item in catalog}) != len(catalog):
    raise SystemExit("Повторяющиеся идентификаторы сценариев")
with urlopen(base + "/api/runs", timeout=5) as response:
    if not isinstance(json.load(response), list):
        raise SystemExit("Не удалось получить историю запусков")
print(f"Панель доступна. LIVE-сценариев — {len(catalog)}. Запусков не выполнялось.")
