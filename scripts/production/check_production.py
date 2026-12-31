"""Run each production pair once against the JARs from the current build."""

import argparse
import json
import os
import shutil
import subprocess
import sys
import tempfile
import time
from pathlib import Path

from . import releases as production


def check_sample(profile, loader, mc):
    access = {"neoforge": "NeoForge AT", "forge": "Forge AT", "fabric": "Fabric AW"}[loader]
    log = profile / "client-gradle.log"
    lines = log.read_text(encoding="utf-8", errors="replace").splitlines()
    target = "ResourceLocation" if mc in ("1.10.2", "1.11.2", "1.12.2", "1.13.2", "1.14.4", "1.15.2") else "ResourceKey"
    markers = [f"hello_multiver {target} Mixin applied", f"hello_multiver {access} applied: hello_multiver:example"]
    launch_wrapper = production.releases()[mc].launch_wrapper
    if launch_wrapper:
        markers.append(f"hello_multiver lang applied: Hello from Minecraft {mc}!")
    for marker in markers:
        if not any(line.endswith(marker) for line in lines):
            raise ValueError(f"{log}: missing {marker}")
    if launch_wrapper:
        return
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
        sample_env = dict(env, MCE2E_MODS_DIR=mods)
        if not production.releases()[mc].launch_wrapper:
            sample_env["JAVA_TOOL_OPTIONS"] = "-Dhello_multiver.datagen=generated-sample"
        subprocess.run([*client, "--scenario", "packages/scenario/cases/smoke/title-screen.json",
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
    opengl = release != production.CURRENT
    classic = mc in production.CLASSIC_RELEASES
    java_home = "JAVA_HOME" if release == production.CURRENT else f"JAVA_HOME_{release.java}_X64"
    java = Path(os.environ[java_home], "bin", "java.exe" if os.name == "nt" else "java")
    root = release.root(loader)
    prepare = [sys.executable, "-m", "scripts.production.prepare", "--minecraft", mc, "--loader", loader, "--java", java]
    subprocess.run(prepare, check=True)
    subprocess.run([*prepare, "--server"], check=True)

    env = dict(os.environ, MCE2E_MINECRAFT=mc)
    if opengl:
        env["LIBGL_ALWAYS_SOFTWARE"] = "true"
        name = "mc1.17.1-1.20.1-dedicated" if classic else "mc1.21.1-dedicated"
        if not release.game_test:
            name = f"mc{mc}-dedicated" if release.launch_wrapper else "mc1.16.5-dedicated"
            print(f"{mc} {loader}: GameTest unsupported; verifying sand fall on a dedicated server", flush=True)
        scenario = f"cases/smoke/{name}"
    else:
        env.update(JAVA_TOOL_OPTIONS="-Drenderpearl.vulkan.allowcpudevice=true", SDL_VIDEODRIVER="x11")
        scenario, name = "cases/fixture-mod/gametest-dedicated", "gametest-dedicated"
    run_id = f"ci-{root.name}".replace(".", "-")
    client = [
        *([] if os.name == "nt" else ["xvfb-run", "-a"]),
        "java", "-jar", runner, "run", "--loader", loader, "--headless",
        "--production-client", root / "client.args",
    ]
    subprocess.run([
        *client,
        *([] if classic else ["--test-mod"]),
        "--production-server", root / "server.args",
        "--scenario", f"packages/scenario/{scenario}.json", "--run-id", run_id,
    ], env=env, check=True)
    check_launch(run_id, name, ("dedicated", "production", loader))
    if classic:
        run_sample(client, env, loader, run_id + "-sample")


def main():
    versions = production.releases()
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--minecraft", choices=versions, nargs="+", default=versions)
    args = parser.parse_args()
    runner, = Path("build/packages/runner-cli/libs").glob("runner-cli-*-all.jar")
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
