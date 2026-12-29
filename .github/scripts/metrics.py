"""Summarize only the numeric performance measurements from a fresh CI emulator."""
import math
import re
import statistics
import sys
from pathlib import Path

rows = [dict(re.findall(r"(\w+)=([0-9.E+-]+|NA)", line))
        for line in Path(sys.argv[1]).read_text().splitlines()]

for key in ("plain_ms", "ready_ms", "warm_ms"):
    values = sorted(int(row[key]) for row in rows if key in row)
    if len(values) != 10:
        raise SystemExit(f"Missing {key} samples")
    p95 = values[math.ceil(len(values) * .95) - 1]
    target = 350 if key == "warm_ms" else 1500
    outcome = "met" if p95 < target else "missed"
    print(f"- {key} n=10 median={statistics.median(values)} p95={p95} target=<{target}ms {outcome}")
    if key != "warm_ms":
        slowest = next(row for row in rows if key in row and int(row[key]) == p95)
        activity = int(slowest["activity_ms"])
        data = int(slowest["data_ms"])
        composition = int(slowest["compose_ms"])
        if not 0 <= activity <= data <= composition <= p95:
            raise SystemExit(f"Invalid startup milestones for {key}")
        print(f"  - p95 sample intervals (ms) · process to Activity {activity} · "
              f"until data ready {data-activity} · until composition {composition-data} · "
              f"until frame commit {p95-composition} · process CPU {slowest['cpu_ms']} ms")

frames = next(row for row in rows if "frames" in row)
print(f"- frames={int(frames['frames'])} missed={int(frames['missed_deadline'])} "
      f"lost={int(frames['callbacks_dropped'])}")
for phase in ("expand", "full", "control"):
    key = phase + "_frames"
    motion = next(row for row in rows if key in row)
    print(f"- {key}={motion[key]} late={motion['late']} dropped={motion['dropped']} "
          f"avg_us={motion['avg_us']} ui_us={motion['ui_us']} ui_p95_us={motion['ui_p95_us']} "
          f"gpu_us={motion['gpu_us']} swap_us={motion['swap_us']}")
loads = [row for row in rows if "pages" in row]
ages = [row for row in rows if "live_count" in row]
if [int(row["live_count"]) for row in ages] != [1, 3, 5]:
    raise SystemExit("Missing live frame age measurements")
for row in ages:
    print(f"- live_count={row['live_count']} oldest_ms={row['oldest_ms']}")
if [int(item["pages"]) for item in loads] != [1, 3, 5]:
    raise SystemExit("Expected all three monitor loads")
print("\n| Live | ms | App PSS KiB | Renderer PSS KiB | Total KiB | Estimated app mAh |")
print("|---|---|---|---|---|---|")
for row in loads:
    print("| {pages} | {elapsed_ms} | {app_kb} | {renderer_kb} | {total_kb} | {app_estimate_mah} |".format(**row))
print("\nEmulator only. NA means no positive UID energy estimate. Physical battery use remains unmeasured.")
