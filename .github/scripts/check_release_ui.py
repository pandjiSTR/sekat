"""Exercise synthetic profiles on the offline, disposable release emulator."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=20)


def wait_for(*labels):
    deadline = time.monotonic() + 45
    while time.monotonic() < deadline:
        path = "/data/local/tmp/sekat-release.xml"
        adb("shell", "rm", "-f", path)
        try:
            adb("shell", "uiautomator", "dump", path)
            root = ET.fromstring(adb("exec-out", "cat", path))
        except (ET.ParseError, subprocess.CalledProcessError):
            time.sleep(1)
            continue
        nodes = {label: item for item in root.iter("node")
                 if item.get("package") == "id.sekat.app" for key in ("text", "content-desc")
                 for label in re.split(r"[,\n]\s*", item.get(key, ""))}
        if all(label in nodes for label in labels):
            return nodes[labels[0]]
        time.sleep(1)
    raise SystemExit("Release UI did not expose the expected controls: " + ", ".join(labels))


def tap(node):
    x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", node.attrib["bounds"]))
    adb("shell", "input", "tap", str((x1+x2)//2), str((y1+y2)//2))


def check(mode):
    default = ("Pengaturan", "Profil A", "Profil B", "Tambah profil")
    if mode == "fresh":
        tap(wait_for(*default, "Tampilan kisi"))
        wait_for("Tampilan", "Bahasa", "Tutup")
        return
    if mode == "seed":
        tap(wait_for("Menu Profil A", "Tampilan kisi", *default))
        tap(wait_for("Pin sesi"))
        tap(wait_for("Tampilan kisi", *default))
    elif mode != "upgraded":
        raise ValueError("Unexpected release check")
    # A changed grid preference and a non-default pin exercise different stores.
    for name, action in (("Profil A", "Lepas pin"), ("Profil B", "Pin sesi")):
        tap(wait_for("Menu " + name, "Tampilan daftar", *default))
        wait_for(action)
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
    wait_for(*default)


try:
    check(sys.argv[1])
finally:
    adb("shell", "rm", "-f", "/data/local/tmp/sekat-release.xml")
