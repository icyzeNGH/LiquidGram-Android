#!/usr/bin/env python3
"""Build and publish a LiquidGram Android release to GitHub Releases (icyzeNGH/LiquidGram-Android).

Usage:
  python Tools/publish_android_release.py --version 0.7.8 --notes "Что нового" [--commit]
"""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import sys

REPO = "icyzeNGH/LiquidGram-Android"
ROOT = Path(__file__).resolve().parent.parent
GH = shutil.which("gh") or r"C:\Program Files\GitHub CLI\gh.exe"


def run(cmd, **kwargs):
    print("+", " ".join(str(c) for c in cmd), flush=True)
    subprocess.run([str(c) for c in cmd], check=True, **kwargs)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--version", required=True, help="Version X.Y.Z (must be 5 chars like 0.7.8 for simplicity)")
    ap.add_argument("--notes", default="", help="Release notes body")
    ap.add_argument("--commit", action="store_true", help="Commit the version bump before release")
    args = ap.parse_args()

    gp = ROOT / "gradle.properties"
    text = gp.read_text(encoding="utf-8")
    import re
    text, n = re.subn(r"(?m)^APP_VERSION_NAME=.*$", f"APP_VERSION_NAME={args.version}", text, count=1)
    if n != 1:
        sys.exit("APP_VERSION_NAME not found in gradle.properties")
    gp.write_text(text, encoding="utf-8")

    env = os.environ.copy()
    env.setdefault("JAVA_HOME", r"D:\Kimi\Liquidgram\.toolchain\jdk-17")
    env.setdefault("ANDROID_HOME", r"D:\Kimi\Liquidgram\.toolchain\sdk")
    env.setdefault("GRADLE_USER_HOME", r"D:\Kimi\Liquidgram\.toolchain\gradle-home")
    env.setdefault("BUILD_PYTHON", r"D:\Kimi\Liquidgram\.toolchain\python-3.11\python.exe")
    env.setdefault("CMAKE_BUILD_PARALLEL_LEVEL", "4")

    run(["./gradlew.bat" if os.name == "nt" else "./gradlew",
         ":TMessagesProj:assembleFullArm64Debug", "--console=plain"], cwd=ROOT, env=env)

    out_dir = ROOT / "TMessagesProj" / "build" / "outputs" / "apk" / "fullArm64" / "debug"
    apks = sorted(out_dir.glob("*.apk"), key=lambda p: p.stat().st_mtime, reverse=True)
    if not apks:
        sys.exit("APK not found after build")

    rel_dir = ROOT / "build" / "liquidgram-releases"
    rel_dir.mkdir(parents=True, exist_ok=True)
    asset = rel_dir / f"LiquidGram-{args.version}-android-arm64.apk"
    shutil.copy2(apks[0], asset)
    print("Asset ready:", asset, asset.stat().st_size, "bytes")

    if args.commit:
        run(["git", "add", "gradle.properties"], cwd=ROOT)
        run(["git", "commit", "-m", f"chore: release LiquidGram Android {args.version}"], cwd=ROOT)
        run(["git", "push", "origin", "HEAD"], cwd=ROOT, env=env)

    tag = f"v{args.version}"
    run([GH, "release", "create", tag, str(asset),
         "--repo", REPO, "--title", f"LiquidGram {args.version} (Android)", "--notes", args.notes or f"LiquidGram {args.version} для Android (arm64)."],
        cwd=ROOT, env=env)
    print(f"Published {tag}. Clients >= 0.7.7 will auto-download and offer one-tap install.")


if __name__ == "__main__":
    main()
