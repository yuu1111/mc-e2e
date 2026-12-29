"""Run each Linux production pair once against the JARs from the current build."""

import argparse
import importlib
import json
import os
import shutil
import subprocess
import sys
import tempfile
import time
from pathlib import Path


production = importlib.import_module("prepare-production")


def check_sample(profile, loader, mc):
    access = {"neoforge": "NeoForge AT", "forge": "Forge AT", "fabric": "Fabric AW"}[loader]
    log = profile / "client-gradle.log"
    lines = log.read_text(encoding="utf-8", errors="replace").splitlines()
    for marker in ("hello_multiver ResourceKey Mixin applied",
                   f"hello_multiver {access} applied: hello_multiver:example"):
        if not any(line.endswith(marker) for line in lines):
            raise ValueError(f"{log}: missing {marker}")
    lang = profile / "client/generated-sample/assets/hello_multiver/lang/en_us.json"
    data = json.loads(lang.read_bytes())
    greeting = data.get("hello_multiver.greeting") if isinstance(data, dict) else None
    if greeting != f"Hello from Minecraft {mc}!":
        raise ValueError(f"{lang}: unexpected greeting: {greeting!r}")


def run_sample(client, env, loader, run_id):
    mc = env["MCE2E_MINECRAFT"]
    sample = production.MULTIVER / "packages/sample/build/libs" / f"hello-multiver-{mc}-{loader}.jar"
    with tempfile.TemporaryDirectory() as mods:
        shutil.copyfile(sample, Path(mods, sample.name))
        sample_env = dict(env, MCE2E_MODS_DIR=mods, JAVA_TOOL_OPTIONS="-Dhello_multiver.datagen=generated-sample")
        subprocess.run([*client, "--scenario", "packages/scenario/examples/smoke/title-screen.json",
                        "--run-id", run_id], env=sample_env, check=True)
    check_launch(run_id, "title-screen", ("integrated", "production-client", loader))
    check_sample(Path("profile/runs", run_id), loader, mc)


def check_launch(run_id, name, expected):
    timings = Path("artifacts/runs", run_id, name, "timings.json")
    result = json.loads(timings.read_bytes())
    mode = (result["serverMode"], result["launchMode"], result["loader"])
    if mode != expected:
        raise ValueError(f"{timings}: unexpected launch: {mode}")


def run_pair(release, loader, runner):
    mc = release.minecraft
    legacy = release != production.CURRENT
    bridge = release in production.BRIDGES.values()
    java_home = f"JAVA_HOME_{release.java}_X64" if legacy else "JAVA_HOME"
    java = Path(os.environ[java_home]) / "bin/java"
    root = release.root(loader)
    prepare = [sys.executable, "scripts/prepare-production.py", "--minecraft", mc, "--loader", loader, "--java", java]
    subprocess.run(prepare, check=True)
    subprocess.run([*prepare, "--server"], check=True)

    env = dict(os.environ, MCE2E_MINECRAFT=mc)
    if legacy:
        env["LIBGL_ALWAYS_SOFTWARE"] = "true"
        scenario = "1.20.1/dedicated" if bridge else f"{mc}/dedicated"
        name = "bridge120-dedicated" if bridge else "bridge121-dedicated"
    else:
        env.update(JAVA_TOOL_OPTIONS="-Drenderpearl.vulkan.allowcpudevice=true", SDL_VIDEODRIVER="x11")
        scenario, name = "examples/test-mod/gametest-dedicated", "gametest-dedicated"
    run_id = f"ci-{root.name}".replace(".", "-")
    client = [
        "xvfb-run", "-a", "java", "-jar", runner, "run", "--loader", loader, "--headless",
        "--production-client", root / "client.args",
    ]
    subprocess.run([
        *client,
        *([] if bridge else ["--test-mod"]),
        "--production-server", root / "server.args",
        "--scenario", f"packages/scenario/{scenario}.json", "--run-id", run_id,
    ], env=env, check=True)
    check_launch(run_id, name, ("dedicated", "production", loader))
    if bridge:
        run_sample(client, env, loader, run_id + "-sample")


def main():
    versions = production.releases()
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--minecraft", choices=versions, nargs="+", default=versions)
    args = parser.parse_args()
    runner, = Path("packages/runner-cli/build/libs").glob("runner-cli-*-all.jar")
    failed = []
    for mc in args.minecraft:
        for loader in versions[mc].loaders:
            label = f"{mc} {loader}"
            print(f"::group::Production {label}", flush=True)
            start = time.monotonic()
            try:
                run_pair(versions[mc], loader, runner)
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
