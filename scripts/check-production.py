"""Run each Linux production pair once against the JARs from the current build."""

import json
import os
from pathlib import Path
import subprocess
import sys
import time


def run_pair(mc, loader, runner):
    legacy = mc != "26.4.1"
    java_home = {"1.20.1": "JAVA_HOME_17_X64", "1.21.1": "JAVA_HOME_21_X64"}.get(mc, "JAVA_HOME")
    java = Path(os.environ[java_home]) / "bin/java"
    folder = "production" + ("-fabric" if loader == "fabric" else "") + (f"-{mc}" if legacy else "")
    root = Path("artifacts", folder)
    prepare = [sys.executable, "scripts/prepare-production.py", "--minecraft", mc, "--loader", loader, "--java", java]
    subprocess.run(prepare, check=True)
    subprocess.run([*prepare, "--server"], check=True)

    env = dict(os.environ, MCE2E_MINECRAFT=mc)
    if legacy:
        env["LIBGL_ALWAYS_SOFTWARE"] = "true"
        scenario = f"{mc}/dedicated"
        name = "bridge120-dedicated" if mc == "1.20.1" else "bridge121-dedicated"
    else:
        env.update(JAVA_TOOL_OPTIONS="-Drenderpearl.vulkan.allowcpudevice=true", SDL_VIDEODRIVER="x11")
        scenario, name = "examples/gametest-dedicated", "gametest-dedicated"
    run_id = f"ci-{folder}".replace(".", "-")
    subprocess.run([
        "xvfb-run", "-a", "java", "-jar", runner, "run", "--loader", loader, "--headless",
        *([] if mc == "1.20.1" else ["--test-mod"]),
        "--production-client", root / "client.args", "--production-server", root / "server.args",
        "--scenario", f"packages/scenario/{scenario}.json", "--run-id", run_id,
    ], env=env, check=True)
    timings = Path("artifacts/runs", run_id, name, "timings.json")
    result = json.loads(timings.read_bytes())
    mode = (result["serverMode"], result["launchMode"], result["loader"])
    if mode != ("dedicated", "production", loader):
        raise ValueError(f"Unexpected launch: {mode}")


def main():
    runner, = Path("packages/runner-cli/build/libs").glob("runner-cli-*-all.jar")
    failed = []
    for mc in ("26.4.1", "1.21.1", "1.20.1"):
        for loader in ("neoforge", "fabric"):
            label = f"{mc} {loader}"
            print(f"::group::Production {label}", flush=True)
            start = time.monotonic()
            try:
                run_pair(mc, loader, runner)
            except (OSError, subprocess.CalledProcessError, ValueError, KeyError) as exc:
                print(f"::error::{label}: {exc}", flush=True)
                failed.append(label)
            finally:
                print("::endgroup::", flush=True)
            status = "FAIL" if label in failed else "PASS"
            print(f"{status} production {label} {time.monotonic() - start:.1f}s", flush=True)
    if failed:
        sys.exit("Failed production pairs: " + ", ".join(failed))


if __name__ == "__main__":
    main()
