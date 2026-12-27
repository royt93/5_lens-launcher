#!/usr/bin/env python3
"""Reads a release bundle and reports how far the app is from Play's DEX code-optimization thresholds.

Play enforces 25 percent shrinking, optimization and obfuscation only when the uploaded artifact has at least 10 MB of
uncompressed DEX (apps). The percentages come from BUNDLE-METADATA/com.android.tools/r8.json. The file stores the share of
code NOT subject to each step, so the score used here is 100 minus that value; that reading is an inference, confirm it
with `android analyze` on the bundle you upload.

Exit codes: 0 fine, 1 a score is under the line, 2 the margin is thin (a warning), 3 the bundle could not be read.
"""
import json
import sys
import zipfile
from pathlib import Path

R8_JSON = "BUNDLE-METADATA/com.android.tools/r8.json"
DEX_FLOOR_MB = 10.0
DEX_WARN_MB = 9.0
SCORE_LINE = 25.0
SCORE_WARN = 26.0
BYTES_PER_MB = 1024 * 1024
FIELDS = {
    "shrinking": "noShrinkingPercentage",
    "optimization": "noOptimizationPercentage",
    "obfuscation": "noObfuscationPercentage",
}


def analyse(bundle: Path) -> dict:
    with zipfile.ZipFile(bundle) as z:
        names = z.namelist()
        dex_bytes = sum(z.getinfo(n).file_size for n in names if n.endswith(".dex"))
        stats = json.loads(z.read(R8_JSON))["stats"] if R8_JSON in names else {}
    scores = {k: round(100.0 - stats[f], 2) for k, f in FIELDS.items() if f in stats}
    return {"dex_mb": round(dex_bytes / BYTES_PER_MB, 2), "scores": scores}


def verdict(result: dict) -> int:
    scores = result["scores"]
    if len(scores) != len(FIELDS):
        return 3
    if min(scores.values()) < SCORE_LINE:
        return 1
    if result["dex_mb"] >= DEX_WARN_MB or min(scores.values()) < SCORE_WARN:
        return 2
    return 0


def main(argv: list) -> int:
    if len(argv) != 2:
        bundles = sorted(Path("app/build/outputs/bundle").glob("*Release/*.aab"))
        if not bundles:
            print("no bundle given and none under app/build/outputs/bundle")
            return 3
        bundle = bundles[-1]
    else:
        bundle = Path(argv[1])
    try:
        result = analyse(bundle)
    except (OSError, KeyError, ValueError, zipfile.BadZipFile) as error:
        print(f"cannot read {bundle}: {error}")
        return 3
    code = verdict(result)
    enforced = result["dex_mb"] >= DEX_FLOOR_MB
    print(f"{bundle.name}: dex {result['dex_mb']} MB (floor {DEX_FLOOR_MB}, enforced: {enforced}), scores {result['scores']}")
    print({0: "OK", 1: "FAIL: a score is under 25", 2: "WARN: thin margin", 3: "UNREADABLE"}[code])
    return code


if __name__ == "__main__":
    sys.exit(main(sys.argv))
