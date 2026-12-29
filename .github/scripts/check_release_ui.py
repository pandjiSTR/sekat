"""Read only the synthetic first-run UI on the offline, disposable release emulator."""
import re
import subprocess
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


settings = wait_for("Pengaturan", "Profil A", "Profil B", "Tambah profil")
x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", settings.attrib["bounds"]))
adb("shell", "input", "tap", str((x1+x2)//2), str((y1+y2)//2))
wait_for("Tampilan", "Bahasa", "Tutup")
adb("shell", "rm", "-f", "/data/local/tmp/sekat-release.xml")
