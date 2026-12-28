"""Check the merged manifest of the release APK on the GitHub runner."""
import os
import sys
import xml.etree.ElementTree as ET

root = ET.parse(sys.argv[1]).getroot()
android = "{http://schemas.android.com/apk/res/android}"
app = root.find("application")
if app is None or root.get("package") != "id.sekat.app":
    raise SystemExit("Unexpected release package")
for key in ("allowBackup", "usesCleartextTraffic"):
    if app.get(android + key) != "false":
        raise SystemExit(f"Expected {key} disabled")
if app.get(android + "debuggable", "false") != "false" or not app.get(android + "dataExtractionRules"):
    raise SystemExit("Check release debugging and backup policy")
required = {"android.permission." + name for name in ("INTERNET", "USE_BIOMETRIC", "ACCESS_COARSE_LOCATION")}
allowed = required | {"id.sekat.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}
permissions = {node.get(android + "name") for node in root if node.tag.startswith("uses-permission")}
if permissions - allowed or required - permissions:
    raise SystemExit(f"Review permissions. New {permissions - allowed}, missing {required - permissions}")
exports = set()
for node in app:
    if node.get(android + "exported") != "true":
        continue
    name = node.get(android + "name")
    exports.add(name)
    if node.tag == "activity" and name in ("id.sekat.app.MainActivity", ".MainActivity"):
        continue
    if (node.tag == "receiver" and name == "androidx.profileinstaller.ProfileInstallReceiver"
            and node.get(android + "permission") == "android.permission.DUMP"):
        continue
    raise SystemExit(f"Unexpected component exported by release APK: {name}")
if not exports.intersection({"id.sekat.app.MainActivity", ".MainActivity"}):
    raise SystemExit("Missing launcher activity")
with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as report:
    print("- Release APK manifest checked · backup, HTTPS, debugging, permissions and exports", file=report)
    print("- Requested permissions · " + ", ".join(sorted(permissions)), file=report)
    print("- Exported components · " + ", ".join(sorted(exports)), file=report)
