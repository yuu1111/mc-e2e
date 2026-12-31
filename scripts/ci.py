import argparse
import hashlib
import json
import os
import shlex
import subprocess
import sys
import tempfile
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

if __package__:
    from .production import releases as production
else:
    from production import releases as production

JDKS = ("-Dorg.gradle.java.installations.fromEnv=JAVA_HOME_8_X64,JAVA_HOME_16_X64,"
        "JAVA_HOME_17_X64,JAVA_HOME_21_X64,JAVA_HOME")
GRADLE = ("./gradlew", "--no-daemon", "-Dorg.gradle.internal.http.socketTimeout=120000", JDKS)
XVFB = ("xvfb-run", "-a")
PYTHON = sys.executable


def timed(phase, *args):
    start = time.monotonic()
    try:
        return phase(*args)
    finally:
        elapsed = time.monotonic() - start
        print(f"CI timing: {phase.__name__} {elapsed:.1f}s", flush=True)


def run(*command, cwd=None, env=None):
    print(shlex.join(map(str, command)), flush=True)
    subprocess.run(command, check=True, cwd=cwd, env=env)


def check_gametest(command, log, *, vanilla=False):
    required = {b"mce2e120:sand_falls passed"}
    if vanilla:
        required.add(b"mce2e120:tracker passed")
    print(shlex.join(command), flush=True)
    with log.open("wb") as output, subprocess.Popen(command, stdout=subprocess.PIPE) as process:
        for line in process.stdout:
            output.write(line)
            sys.stdout.buffer.write(line)
            sys.stdout.buffer.flush()
            required = {marker for marker in required if marker not in line}
        if process.wait():
            raise subprocess.CalledProcessError(process.returncode, command)
    if required:
        raise RuntimeError(f"{log}: missing {min(required).decode()}")


def build_classic(release):
    mc = release.minecraft
    projects = tuple(release.forge_project if loader == release.forge_loader else loader for loader in release.loaders)
    run(*GRADLE, *(f":packages:{mc}:{project}:assemble" for project in projects),
        ":packages:runner-cli:runnerJar")
    run(*GRADLE, "--max-workers=2", "-p", "packages/sample",
        *(f":{mc}-{loader}:verifyArtifacts" for loader in release.loaders), cwd=production.MULTIVER)
    if not release.game_test:
        return
    Path("build").mkdir(exist_ok=True)
    for project in projects:
        check_gametest([*GRADLE, "--no-configuration-cache",
                        f":packages:{mc}:{project}:runGameTestServer"], Path(f"build/gametest-{mc}-{project}.log"),
                       vanilla=not release.forge_game_test and project == release.forge_project)


def check_renames():
    games = []
    releases = production.releases()
    for mc in sorted(releases, key=lambda v: tuple(map(int, v.split(".")))):
        release = releases[mc]
        if release in (production.MC_1_11_2, production.MC_1_12_2, production.MC_1_13_2, production.MC_1_14_4, production.MC_1_15_2, production.MC_1_16_5):
            games.append(release.forge_build_directory / "forgegradle/minecraft.jar")
            continue
        name = "minecraft-patched" if release == production.CURRENT else release.forge_artifact
        games.append(release.forge_build_directory / "moddev/artifacts" / f"{name}-{release.forge_version}.jar")
    run(PYTHON, production.MULTIVER / "scripts/renames/check.py", "--minecraft-jars", *games)


def build_all():
    run(*GRADLE, "--max-workers=2", "verifyAll", "build", "test", ":packages:runner-cli:runnerJar")


def check_python():
    run(PYTHON, "-m", "compileall", "-q", "scripts")
    run(PYTHON, "-m", "unittest", "discover", "-s", "scripts/tests")


def install_rendering_tools():
    apt = ("sudo", "timeout", "--kill-after=15s", "180s", "apt-get",
           "-o", "Acquire::Retries=0", "-o", "Acquire::http::Timeout=30", "-o", "Acquire::https::Timeout=30")
    run(*apt, "update", "--error-on=any")
    run(*apt, "install", "-y", "mesa-vulkan-drivers", "vulkan-tools", "mesa-utils", "xvfb", "xauth")
    run(*XVFB, "glxinfo", "-B", env=dict(os.environ, LIBGL_ALWAYS_SOFTWARE="true"))


def scenarios(runner, loader, prefix, paths, env):
    for path in paths:
        flags = ["--test-mod"] if path.startswith("examples/test-mod/") else []
        run(*XVFB, "java", "-jar", runner, "run", "--loader", loader, "--headless", *flags,
            "--scenario", f"packages/scenario/{path}.json", "--run-id", f"{prefix}-{loader}-{Path(path).name}",
            env=env)


def save_hashes(root):
    hashes = {}
    for path in root.rglob("*"):
        if path.is_file():
            with path.open("rb") as stream:
                hashes[path.relative_to(root)] = hashlib.file_digest(stream, "sha256").digest()
    return hashes


def check_saved_world(runner, loader, prefix, env):
    templates = Path("packages/scenario/fixtures/templates")
    templates.mkdir(parents=True, exist_ok=True)
    client = (*XVFB, "java", "-jar", runner, "run", "--loader", loader, "--headless")
    with tempfile.TemporaryDirectory(dir=templates) as save, tempfile.TemporaryDirectory() as temp:
        run(*client, "--scenario", "packages/scenario/examples/smoke/mc1.17.1-1.20.1-integrated.json",
            "--run-id", f"{prefix}-{loader}-integrated", "--template-output", Path(save).name, env=env)
        original = save_hashes(Path(save))
        fixture = Path(temp, "saved.json")
        fixture.write_text(json.dumps({
            "source": "template", "template": Path(save).name, "worldName": "reopened",
        }), encoding="utf-8")
        scenario = Path(temp, "reopen.json")
        scenario.write_text(json.dumps({
            "name": "reopen", "fixture": str(fixture), "server": "integrated",
            "steps": [
                {"action": "waitForState", "client": {"inWorld": True}, "server": {"seed": 1234567890}},
                {"action": "observe", "target": "block", "x": 0, "y": 100, "z": 2,
                 "expect": {"block": "minecraft:gold_block"}},
            ],
        }), encoding="utf-8")
        run(*client, "--scenario", str(scenario), "--run-id", f"{prefix}-{loader}-reopen", env=env)
        if save_hashes(Path(save)) != original:
            raise RuntimeError(f"run modified the source template: {save}")
        run(*XVFB, PYTHON, "-m", "scripts.drive.check_drive", "--minecraft", env["MCE2E_MINECRAFT"], "--loader", loader,
            "--mode", "integrated", "--saved-fixture", str(fixture), env=env)
        if save_hashes(Path(save)) != original:
            raise RuntimeError(f"drive modified the source template: {save}")
        print(f"PASS {prefix}-{loader}: run and drive reopened the world without modifying {len(original)} files")


def check_classic(runner, release):
    mc = release.minecraft
    prefix = "ci-" + mc.replace(".", "-")
    env = dict(os.environ, MCE2E_MINECRAFT=mc, LIBGL_ALWAYS_SOFTWARE="true")
    for loader in release.loaders:
        if release == production.MC_1_20_1:
            scenarios(runner, loader, prefix, ("examples/smoke/mc1.17.1-1.20.1-integrated",), env)
        else:
            check_saved_world(runner, loader, prefix, env)
        scenarios(runner, loader, prefix, (
            "examples/smoke/mc1.17.1-1.20.1-dedicated", "examples/test-mod/mc1.17.1-1.20.1-machine",
            "examples/gameplay/tick-freeze", "examples/gameplay/recipe",
            "examples/gameplay/smithing-template" if release == production.MC_1_20_1 else "examples/gameplay/smithing-two-slot",
        ), env)
        run(*XVFB, "java", "-jar", runner, "run-suite", "--loader", loader, "--headless",
            "--suite", "packages/scenario/examples/suites/mc1.17.1-1.20.1-suite.json", "--run-id", f"{prefix}-{loader}-suite", env=env)
        run(*XVFB, PYTHON, "-m", "scripts.drive.check_drive", "--minecraft", mc, "--loader", loader, env=env)
    run(PYTHON, "-m", "scripts.production.check_production", "--minecraft", mc)


def check_graphics(runner, full):
    drivers = sorted(Path("/usr/share/vulkan/icd.d").glob("lvp_icd*.json"))
    if not drivers or not drivers[0].is_file():
        raise FileNotFoundError("Missing Lavapipe Vulkan ICD")
    production_env = dict(os.environ, VK_DRIVER_FILES=str(drivers[0]))
    vulkan = dict(production_env, JAVA_TOOL_OPTIONS="-Drenderpearl.vulkan.allowcpudevice=true", SDL_VIDEODRIVER="x11")
    run(*XVFB, "vulkaninfo", "--summary", env=vulkan)
    opengl = dict(os.environ, MCE2E_MINECRAFT="1.21.1", LIBGL_ALWAYS_SOFTWARE="true")
    if not full:
        scenarios(runner, production.CURRENT.forge_loader, "ci", ("examples/smoke/title-screen",), vulkan)
        scenarios(runner, "fabric", "ci-121", ("examples/smoke/title-screen",), opengl)
        return
    for loader in production.CURRENT.loaders:
        scenarios(runner, loader, "ci", (
            "examples/smoke/title-screen", "examples/test-mod/gametest-integrated",
            "examples/test-mod/gametest-dedicated",
        ), vulkan)
    for loader in production.MC_1_21_1.loaders:
        scenarios(runner, loader, "ci-121", (
            "examples/smoke/title-screen", "examples/smoke/mc1.21.1-integrated", "examples/smoke/mc1.21.1-dedicated",
            "examples/gameplay/packs-1.21.1-integrated", "examples/gameplay/packs-1.21.1-dedicated", "examples/ui/render-menu",
            "examples/test-mod/machine-integrated",
        ), opengl)
    run(PYTHON, "-m", "scripts.production.check_production", "--minecraft", "26.4.1", "1.21.1", env=production_env)


def smoke():
    with ThreadPoolExecutor(max_workers=1) as background:
        build = background.submit(timed, build_all)
        timed(check_python)
        timed(install_rendering_tools)
        build.result()
        renames = background.submit(timed, check_renames)
        runner, = Path("build/packages/runner-cli/libs").glob("runner-cli-*-all.jar")
        timed(check_graphics, str(runner), False)
        renames.result()


def main():
    parser = argparse.ArgumentParser(description="Run one Ubuntu CI track, including apt installation of Mesa and Xvfb.")
    parser.add_argument("--track", choices=("smoke", "26.4.1+1.21.1", *production.CLASSIC_RELEASES), default="smoke")
    args = parser.parse_args()
    if args.track == "smoke":
        timed(smoke)
        return
    release = production.CLASSIC_RELEASES.get(args.track)
    if release:
        build_classic(release)
    else:
        run(PYTHON, "-m", "scripts.production.check_mojang", "--warn-on-revision")
        build_all()
        check_python()
        check_renames()
        run(PYTHON, "-m", "scripts.generate_preset_suites", "--server", "dedicated")
    install_rendering_tools()
    if release and not release.game_test:
        run(PYTHON, "-m", "scripts.production.check_production", "--minecraft", release.minecraft)
        return
    runner, = Path("build/packages/runner-cli/libs").glob("runner-cli-*-all.jar")
    if release:
        check_classic(str(runner), release)
    else:
        check_graphics(str(runner), True)


if __name__ == "__main__":
    main()
