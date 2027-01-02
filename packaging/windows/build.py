"""Pack a Maven-built Flower QA service with its Windows x64 dependencies."""
import hashlib
import io
import json
from pathlib import Path
import shutil
import sys
import urllib.request
from zipfile import ZIP_DEFLATED, ZipFile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
CACHE = ROOT / "target" / "downloads"
JRE = ("https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/"
       "OpenJDK21U-jre_x64_windows_hotspot_21.0.13.1_2.zip")
JRE_SHA = "e15ee1e54a5a3b38027a09cedfa87bc3348d7dd3ce50866dd3d9671d7fffc6c1"
CHROMIUM_SHA = {"1200": "4b4d412c65ffa6486eebdeb7ca05186c9598f90a60fb67e201fb8afa27776ab6"}
FIREFOX_SHA = {"1497": "1e8cbb679ed348871ebb71635090f1722a6d461e541ee5e417ec28ab28ace766"}


def download(url, digest):
    CACHE.mkdir(parents=True, exist_ok=True)
    file = CACHE / (digest + ".zip")
    if not file.exists():
        temp = file.with_suffix(".part")
        with urllib.request.urlopen(url, timeout=180) as response, temp.open("wb") as target:
            shutil.copyfileobj(response, target)
        temp.replace(file)
    with file.open("rb") as stream:
        checksum = hashlib.sha256()
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            checksum.update(block)
    if checksum.hexdigest() != digest:
        file.unlink()
        raise ValueError(f"SHA-256 mismatch for {url}")
    return ZipFile(file)


def windows_driver(data):
    # Keep the Playwright Java classes, notices and Windows driver only.
    output = io.BytesIO()
    with ZipFile(io.BytesIO(data)) as source, ZipFile(output, "w", ZIP_DEFLATED) as dest:
        meta = json.loads(source.read("driver/win32_x64/package/browsers.json"))
        for path in source.namelist():
            if not path.startswith("driver/") or path.startswith("driver/win32_x64/"):
                dest.writestr(path, source.read(path))
    revisions = {b["name"]: b["revision"] for b in meta["browsers"]}
    return output.getvalue(), revisions


def build(jar):
    archive = ROOT / "target" / "FlowerQA-Windows-x64.zip"
    base = "FlowerQA/"
    with ZipFile(jar) as source, ZipFile(archive.with_suffix(".part"), "w", ZIP_DEFLATED) as dest:
        driver = next(p for p in source.namelist() if p.startswith("BOOT-INF/lib/driver-bundle-"))
        bundle, revisions = windows_driver(source.read(driver))
        for path in source.namelist():
            if path.endswith("/"):
                continue
            if path.startswith("BOOT-INF/classes/"):
                dest.writestr(base + "app/" + path.removeprefix("BOOT-INF/classes/"), source.read(path))
            elif path.startswith("BOOT-INF/lib/"):
                dest.writestr(base + "lib/" + Path(path).name, bundle if path == driver else source.read(path))
        with download(JRE, JRE_SHA) as java:
            for path in java.namelist():
                if not path.endswith("/"):
                    dest.writestr(base + "runtime/" + path.split("/", 1)[1], java.read(path))
        for name, hashes in (("chromium", CHROMIUM_SHA), ("firefox", FIREFOX_SHA)):
            revision = revisions[name]
            url = ("https://cdn.playwright.dev/dbazure/download/playwright/builds/"
                   f"{name}/{revision}/{name}-win64.zip")
            prefix = base + f"browsers/{name}-{revision}/"
            with download(url, hashes[revision]) as browser:
                for path in browser.namelist():
                    if not path.endswith("/"):
                        dest.writestr(prefix + path, browser.read(path))
        for name in ("Start.cmd", "README.txt"):
            text = (HERE / name).read_text(encoding="utf-8").replace("\n", "\r\n")
            dest.writestr(base + name, text.encode("ascii" if name.endswith(".cmd") else "utf-8-sig"))
        dest.write(ROOT / "README.md", base + "README.md")
    archive.with_suffix(".part").replace(archive)
    print(archive)


if __name__ == "__main__":
    build(Path(sys.argv[1]))
