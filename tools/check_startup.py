# SPDX-License-Identifier: AGPL-3.0-only
# Adapted from RedefineNCM_NPatch contributors' startup checks; see THIRD_PARTY_NOTICES.md.
"""Cold-start the installed RedefineBili integration APK. No installs or data resets."""

import argparse
import json
import re
import subprocess
import time
from pathlib import Path
from zipfile import BadZipFile, ZipFile

from pack_entry import ASSETS, DEFAULT_PROFILE, HOST, PROFILES, RELEASE, sha, verify_config


def is_expected_launcher(component, target):
    package, _, activity = component.partition("/")
    if activity.startswith("."):
        activity = package + activity
    return package == target and activity == HOST + ".MainActivityV2"


def main_exits(history, target):
    """Identify individual exits even when Android reuses a PID or drops old entries."""
    records = {}
    for block in re.split(r"ApplicationExitInfo #\d+:", history)[1:]:
        stamp = re.search(r"timestamp=(.*?)\s+pid=(\d+)\b", block)
        detail = re.search(r"process=" + re.escape(target) + r"\s+reason=([^\n]+)", block)
        if stamp and detail:
            records[stamp.groups()] = detail[1].strip()
    return records


def expected_apk_digest(path, profile):
    with ZipFile(path) as archive:
        verify_config(json.loads(archive.read(ASSETS + "config.json")), profile)
    return sha(path)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("-s", "--serial", required=True, help="ADB device serial")
    parser.add_argument("--profile", choices=tuple(PROFILES), default=DEFAULT_PROFILE)
    parser.add_argument("--apk", type=Path, required=True,
                        help="Match the installed APK's SHA-256 before stopping the same-package app")
    args = parser.parse_args()
    profile = PROFILES[args.profile]
    target = profile.target
    digest = expected_apk_digest(args.apk, profile)

    def adb(*cmd, timeout=10):
        try:
            return subprocess.run(["adb", "-s", args.serial, *cmd], capture_output=True,
                                  text=True, errors="replace", timeout=timeout)
        except subprocess.TimeoutExpired:
            operation = cmd[1] if cmd[0] == "shell" else cmd[0]
            raise SystemExit(f"ADB {operation} timed out after {timeout}s on {args.serial}; check the connection") from None

    def shell(*cmd, allow_missing=False, timeout=10):
        result = adb("shell", *cmd, timeout=timeout)
        if not (allow_missing and result.returncode == 1 and not result.stderr):
            if result.returncode:
                raise SystemExit(result.stderr.strip() or f"{cmd[0]} failed")
        return result.stdout.strip()

    def pid():
        return shell("pidof", target, allow_missing=True)

    def exits():
        return main_exits(shell("dumpsys", "activity", "exit-info", target), target)

    def foreground():
        window = shell("dumpsys", "window")
        return any("mCurrentFocus=" in line and f" {target}/" in line for line in window.splitlines())

    def exited():
        for (stamp, old_pid), detail in exits().items():
            if (stamp, old_pid) not in previous and (not process or process == old_pid):
                raise SystemExit(f"Integrated process exited: pid={old_pid} at {stamp} reason={detail}")
        raise SystemExit("Integrated process stopped or restarted. No new matching exit record.")

    state = adb("get-state", timeout=5)
    if state.returncode != 0 or state.stdout.strip() != "device":
        detail = state.stderr.strip() or state.stdout.strip() or "no device response"
        raise SystemExit(f"ADB device {args.serial} unavailable: {detail}")

    user = shell("am", "get-current-user")
    if not user.isascii() or not user.isdecimal():
        raise SystemExit("Unable to resolve the device's current Android user")
    installed = shell("pm", "list", "packages", "--user", user, "--show-versioncode", target)
    if f"package:{target} versionCode:{profile.code}" not in installed.splitlines():
        raise SystemExit(f"Expected integration package {target} at build {profile.code}")
    path = shell("pm", "path", "--user", user, target)
    pattern = r"package:(/data/app/(?:[A-Za-z0-9_~+=-]+/)*" + re.escape(target) + r"-[A-Za-z0-9_~+=-]+/base\.apk)"
    match = re.fullmatch(pattern, path)
    if match is None:
        raise SystemExit("Expected a single installed base.apk for the target package")
    installed_digest = shell("sha256sum", match[1]).partition(" ")[0]
    if installed_digest != digest:
        raise SystemExit("Installed APK does not match --apk; no process was stopped")
    intent = ["-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER"]
    launcher = shell("cmd", "package", "resolve-activity", "--brief", "--user", user, *intent, "-p", target)
    component = launcher.splitlines()[-1] if launcher else ""
    if not is_expected_launcher(component, target):
        raise SystemExit("Expected the integrated app's original launcher Activity")
    # Stop only the integrated package. A successful ActivityManager reply can precede death.
    shell("am", "force-stop", "--user", user, target)
    for _ in range(10):
        if not pid():
            break
        time.sleep(0.5)
    else:
        raise SystemExit("Previous integrated process did not stop")
    previous = exits()
    since = shell("date", "+%s")
    if re.fullmatch(r"[0-9]+", since) is None:
        raise SystemExit("Unable to read the device clock for log verification")
    launch = shell("am", "start", "-W", "--user", user, *intent, "-n", component, timeout=20)
    if "Status: ok" not in launch:
        raise SystemExit("ActivityManager did not start the integrated activity")
    process = pid()
    for _ in range(8):
        if process:
            break
        # The first visible frame may be a splash screen, not a running Application.
        time.sleep(0.5)
        process = pid()
    if not process:
        exited()
    if not process.isdecimal():
        raise SystemExit("Expected a single main process")
    marker = f"module={RELEASE} host={profile.version}/{profile.code} "
    expected_level = f"Signature bypass level: {profile.bypass}"
    deadline = time.monotonic() + 20.0
    logs = ""
    focused = False
    marker_seen = False
    while time.monotonic() < deadline:
        if pid() != process:
            exited()
        if foreground():
            focused = True
            logs = shell("logcat", "-b", "main", "-d", "-T", since + ".000", "--pid=" + process,
                         "-s", "RedefineBili:I", "NPatch:I")
            marker_seen = any(marker in line and "framework=NPatch/" in line
                              for line in logs.splitlines())
            if marker_seen:
                break
        time.sleep(1)
    if not focused:
        raise SystemExit("Integrated window not focused. Check the lock screen and any system dialogs.")
    if not marker_seen:
        raise SystemExit("No successful RedefineBili application callback for this launch")
    if "Use manager: false" not in logs or expected_level not in logs:
        raise SystemExit("Expected embedded LSPosed runtime with signature bypass disabled")
    for _ in range(10):
        time.sleep(1)
        if pid() != process:
            exited()
    if pid() != process:
        exited()
    if not foreground():
        raise SystemExit("Integrated window lost focus during the startup check")
    print(f"PASS: {target} pid={process}, foreground after 10s, LSPosed module initialized")


if __name__ == "__main__":
    try:
        main()
    except (BadZipFile, KeyError, OSError, ValueError) as error:
        raise SystemExit(str(error)) from None
