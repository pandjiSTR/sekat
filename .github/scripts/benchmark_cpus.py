"""Limit contention inside this job's own AVD. Never touch other processes."""
import os
import sys
from pathlib import Path


def emulator_processes(launcher):
    # Some emulator versions keep a launcher around and run QEMU as a child.
    yield launcher
    sdk = (Path(os.environ["ANDROID_HOME"]) / "emulator").resolve()
    for thread in Path(f"/proc/{launcher}/task").iterdir():
        try:
            children = (thread / "children").read_text().split()
        except FileNotFoundError:
            continue
        for child in children:
            exe = Path(f"/proc/{child}/exe").resolve()
            if exe.is_relative_to(sdk) and exe.name.startswith("qemu-system-"):
                yield int(child)


def classify(pid):
    workers = []
    guest = []
    for task in Path(f"/proc/{pid}/task").iterdir():
        try:
            # Linux proc_pid_stat(5) field 43 counts guest ticks. Discard fields
            # 1 and 2 as the thread name may itself contain spaces or parentheses.
            fields = (task / "stat").read_text().rsplit(")", 1)[1].split()
        except FileNotFoundError:
            continue
        target = guest if int(fields[43 - 3]) > 0 else workers
        target.append(task)
    return guest, workers


def partition(launcher):
    cpus = sorted(os.sched_getaffinity(launcher))
    guest, workers = max((classify(pid) for pid in emulator_processes(launcher)),
                         key=lambda pair: len(pair[0]))
    if len(guest) != 2 or len(cpus) < 4:
        print(f"- Default scheduling · {len(guest)} KVM threads · {len(cpus)} CPUs")
        return
    # Keep both guest threads eligible for all host CPUs. Bound only the emulator
    # service and renderer threads, including any workers they subsequently create.
    changed = 0
    for task in workers:
        try:
            allowed = os.sched_getaffinity(int(task.name))
            if set(cpus) == allowed and task.exists():
                os.sched_setaffinity(int(task.name), cpus[1:])
                changed += 1
        except ProcessLookupError:
            continue
    print(f"- KVM threads eligible for {len(cpus)} CPUs · {changed} workers on {len(cpus) - 1} CPUs")


partition(int(sys.argv[1]))
