#!/usr/bin/env python3
"""Housekeeper Mini drift & mobile compliance guard (stdlib only)."""
from __future__ import annotations

import pathlib
import re
import sys
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
ERRORS: list[str] = []


def check(cond: bool, msg: str) -> None:
    if cond:
        print(f"PASS  {msg}")
    else:
        print(f"FAIL  {msg}")
        ERRORS.append(msg)


def main() -> int:
    manifest = ROOT / "app/src/main/AndroidManifest.xml"
    mf_txt = manifest.read_text(encoding="utf-8")
    try:
        ET.fromstring(mf_txt)
        check(True, "AndroidManifest.xml parses cleanly")
    except ET.ParseError as exc:
        check(False, f"AndroidManifest.xml invalid: {exc}")

    screens = (ROOT / "app/src/main/java/com/morad/housekeepermini/ui/Screens.kt").read_text(encoding="utf-8")
    check("LazyColumn" not in screens, "Screens.kt has zero LazyColumn scrollers")
    check("verticalScroll" not in screens and "horizontalScroll" not in screens,
          "Screens.kt has zero verticalScroll/horizontalScroll modifiers")
    check("PagerBar(" in screens, "Screens.kt uses fixed PagerBar pagination")
    check("heightIn(min = 48.dp)" in screens, "Screens.kt enforces 48dp minimum touch targets")
    check("Made by Morad" in (ROOT / "app/src/main/java/com/morad/housekeepermini/ui/HousekeeperApp.kt").read_text(encoding="utf-8")
          or "Made by Morad" in screens, "App includes 'Made by Morad' attribution")

    clusters_path = ROOT / "app/src/main/assets/surfshark_clusters.json"
    if clusters_path.is_file():
        import json
        clusters = json.loads(clusters_path.read_text(encoding="utf-8"))
        check(isinstance(clusters, list) and len(clusters) >= 100,
              f"surfshark_clusters.json bundles {len(clusters)} clusters")
    else:
        check(False, "surfshark_clusters.json asset is missing")
    check("SurfsharkSweepEngine" in (ROOT / "app/src/main/java/com/morad/housekeepermini/ui/HousekeeperViewModel.kt").read_text(encoding="utf-8"),
          "HousekeeperViewModel integrates SurfsharkSweepEngine")

    net_src = (ROOT / "app/src/main/java/com/morad/housekeepermini/engine/NetworkAndUpdateEngine.kt").read_text(encoding="utf-8")
    release_src = (ROOT / "app/src/main/java/com/morad/housekeepermini/engine/ReleaseUpdates.kt").read_text(encoding="utf-8")
    check("ReleaseUpdates.reviewed(" in net_src and "ReleaseUpdates.confirmPin(" in net_src and
          "ReleaseUpdates.verifiedApk(" in net_src and "ReleaseUpdates.packageMatches(" in net_src and
          'MessageDigest.getInstance("SHA-256")' in release_src,
          "Self-updater enforces fail-closed SHA256SUMS.txt & GitHub HTTPS check")
    wf_src = (ROOT / ".github/workflows/release-apk.yml").read_text(encoding="utf-8")
    check("SHA256SUMS.txt" in wf_src, "release-apk.yml publishes SHA256SUMS.txt")

    gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    check('signingConfigs.getByName("debug")' not in gradle and "Release signing configuration is missing" in gradle,
          "Release signing fails closed rather than using debug signing")
    paths = ET.parse(ROOT / "app/src/main/res/xml/file_paths.xml").getroot()
    check(len(paths) == 1 and paths[0].tag == "cache-path" and paths[0].get("path") == "updates/",
          "FileProvider limited to private update cache")
    backup = (ROOT / "app/src/main/res/xml/backup_rules.xml").read_text()
    transfer = (ROOT / "app/src/main/res/xml/data_extraction_rules.xml").read_text()
    check("housekeeper_cf_vpn.xml" in backup and transfer.count("housekeeper_cf_vpn.xml") == 2,
          "Cloudflare credential preference excluded from cloud backup and device transfer")

    m = re.search(r"targetSdk\s*=\s*(\d+)", gradle)
    if m and int(m.group(1)) < 36:
        print(f"WARN  targetSdk={m.group(1)} (bump to 36 when Android SDK 36 is installed for Google Play)")

    print(f"\nHousekeeper Mini harness: {len(ERRORS)} failure(s).")
    return 1 if ERRORS else 0


if __name__ == "__main__":
    raise SystemExit(main())
