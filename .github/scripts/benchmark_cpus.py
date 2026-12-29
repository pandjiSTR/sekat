"""Limit contention inside this job's own AVD. Never touch other processes."""
import os
import re
import sys
from pathlib import Path


def partition(pid):
    cpus = sorted(os.sched_getaffinity(pid))
    tasks = Path(f"/proc/{pid}/task")
    workers = []
    guest = []
    for task in tasks.iterdir():
        try:
            name = (task / "comm").read_text().strip()
        except FileNotFoundError:
            continue
        target = guest if re.fullmatch(r"CPU [0-9]+/KVM", name) else workers
        target.append(task)
    if len(guest) != 2 or len(cpus) < 4:
        print(f"- Default scheduling · {len(guest)} KVM threads · {len(cpus)} CPUs")
        return
    # Keep both guest threads eligible for all host CPUs. Bound only the emulator
    # service and renderer threads, including any workers they subsequently create.
    for task in workers:
        try:
            allowed = os.sched_getaffinity(int(task.name))
            if set(cpus) == allowed and task.exists():
                os.sched_setaffinity(int(task.name), cpus[1:])
        except ProcessLookupError:
            continue
    print(f"- KVM threads eligible for {len(cpus)} CPUs · renderer pool {len(cpus) - 1}")


partition(int(sys.argv[1]))
