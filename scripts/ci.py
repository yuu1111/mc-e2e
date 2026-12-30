import argparse
import hashlib
import json
import os
import shlex
import subprocess
import sys
import tempfile
from pathlib import Path

if __package__:
    from .production import releases as production
else:
    from production import releases as production

GRADLE = ("./gradlew", "--no-daemon", "-Dorg.gradle.internal.http.socketTimeout=120000")
XVFB = ("xvfb-run", "-a")
PYTHON = sys.executable


def run(*command, cwd=None, env=None):
    print(shlex.join(command), flush=True)
    subprocess.run(command, check=True, cwd=cwd, env=env)


def check_gametest(command, log):
    marker = b"mce2e120:sand_falls passed"
    passed = False
    print(shlex.join(command), flush=True)
    with log.open("wb") as output, subprocess.Popen(command, stdout=subprocess.PIPE) as process:
        for line in process.stdout:
            output.write(line)
            sys.stdout.buffer.write(line)
            sys.stdout.buffer.flush()
            if marker in line:
                passed = True
        if process.wait():
            raise subprocess.CalledProcessError(process.returncode, command)
    if not passed:
        raise RuntimeError(f"{log}: missing {marker.decode()}")


def build_bridge(release):
    mc = release.minecraft
    projects = release.forge_project, "fabric"
    run(*GRADLE, *(f":packages:{mc}:{project}:assemble" for project in projects),
        ":packages:runner-cli:runnerJar")
    run(*GRADLE, "--max-workers=2", "-p", "packages/sample",
        "-Dorg.gradle.java.installations.fromEnv=JAVA_HOME_17_X64,JAVA_HOME_21_X64,JAVA_HOME",
        *(f":{mc}-{loader}:verifyArtifacts" for loader in release.loaders), cwd=production.MULTIVER)
    Path("build").mkdir(exist_ok=True)
    for project in projects:
        check_gametest([*GRADLE, "--no-configuration-cache",
                        f":packages:{mc}:{project}:runGameTestServer"], Path(f"build/gametest-{mc}-{project}.log"))


def build_main():
    run(PYTHON, "-m", "scripts.production.check_mojang", "--warn-on-revision")
    run(*GRADLE, "verifyAll", "build", "test", ":packages:runner-cli:runnerJar")
    run(PYTHON, "-m", "compileall", "-q", "scripts")
    run(PYTHON, "-m", "unittest", "discover", "-s", "scripts/tests")
    run(PYTHON, "-m", "scripts.generate_preset_suites", "--server", "dedicated")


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
        run(*client, "--scenario", "packages/scenario/examples/smoke/bridge120-integrated.json",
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


def check_bridge(runner, release):
    mc = release.minecraft
    prefix = "ci-" + mc.replace(".", "-")
    env = dict(os.environ, MCE2E_MINECRAFT=mc, LIBGL_ALWAYS_SOFTWARE="true")
    for loader in release.loaders:
        if release == production.BRIDGE120:
            scenarios(runner, loader, prefix, ("examples/smoke/bridge120-integrated",), env)
        else:
            check_saved_world(runner, loader, prefix, env)
        scenarios(runner, loader, prefix, (
            "examples/smoke/bridge120-dedicated", "examples/gameplay/tick-freeze", "examples/gameplay/recipe",
            "examples/gameplay/smithing-template" if release == production.BRIDGE120 else "examples/gameplay/smithing-two-slot",
        ), env)
        run(*XVFB, "java", "-jar", runner, "run-suite", "--loader", loader, "--headless",
            "--suite", "packages/scenario/examples/suites/bridge120-suite.json", "--run-id", f"{prefix}-{loader}-suite", env=env)
        run(*XVFB, PYTHON, "-m", "scripts.drive.check_drive", "--minecraft", mc, "--loader", loader, env=env)
    run(PYTHON, "-m", "scripts.production.check_production", "--minecraft", mc)


def check_main(runner):
    drivers = sorted(Path("/usr/share/vulkan/icd.d").glob("lvp_icd*.json"))
    if not drivers or not drivers[0].is_file():
        raise FileNotFoundError("Missing Lavapipe Vulkan ICD")
    production_env = dict(os.environ, VK_DRIVER_FILES=str(drivers[0]))
    vulkan = dict(production_env, JAVA_TOOL_OPTIONS="-Drenderpearl.vulkan.allowcpudevice=true", SDL_VIDEODRIVER="x11")
    run(*XVFB, "vulkaninfo", "--summary", env=vulkan)
    for loader in production.CURRENT.loaders:
        scenarios(runner, loader, "ci", (
            "examples/smoke/title-screen", "examples/test-mod/gametest-integrated",
            "examples/test-mod/gametest-dedicated",
        ), vulkan)
    opengl = dict(os.environ, MCE2E_MINECRAFT="1.21.1", LIBGL_ALWAYS_SOFTWARE="true")
    for loader in production.LEGACY.loaders:
        scenarios(runner, loader, "ci-121", (
            "examples/smoke/title-screen", "examples/smoke/bridge121-integrated", "examples/smoke/bridge121-dedicated",
            "examples/gameplay/packs-legacy-integrated", "examples/gameplay/packs-legacy-dedicated", "examples/ui/render-menu",
            "examples/test-mod/machine-integrated",
        ), opengl)
    run(PYTHON, "-m", "scripts.production.check_production", "--minecraft", "26.4.1", "1.21.1", env=production_env)


def main():
    parser = argparse.ArgumentParser(description="Run one Ubuntu CI track, including apt installation of Mesa and Xvfb.")
    parser.add_argument("--track", choices=("main", *production.BRIDGES), required=True)
    args = parser.parse_args()
    release = production.BRIDGES.get(args.track)
    if release:
        build_bridge(release)
    else:
        build_main()
    install_rendering_tools()
    runner, = Path("packages/runner-cli/build/libs").glob("runner-cli-*-all.jar")
    if release:
        check_bridge(str(runner), release)
    else:
        check_main(str(runner))


if __name__ == "__main__":
    main()
