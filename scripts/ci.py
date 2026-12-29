import argparse
import os
import shlex
import subprocess
import sys
from pathlib import Path

LOADERS = ("neoforge", "fabric")
GRADLE = ("./gradlew", "--no-daemon")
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


def build_bridge120():
    run(*GRADLE, ":packages:1.20.1:neo:assemble", ":packages:1.20.1:fabric:assemble",
        ":packages:runner-cli:runnerJar")
    run(*GRADLE, "--max-workers=2", "-p", "packages/sample",
        "-Dorg.gradle.java.installations.fromEnv=JAVA_HOME_17_X64,JAVA_HOME_21_X64,JAVA_HOME",
        ":1.20.1-neoforge:verifyArtifacts", ":1.20.1-fabric:verifyArtifacts",
        cwd=os.environ.get("ORG_GRADLE_PROJECT_multiverRoot", "../mc-multiver"))
    Path("build").mkdir(exist_ok=True)
    for loader in ("neo", "fabric"):
        check_gametest([*GRADLE, "--no-configuration-cache",
                        f":packages:1.20.1:{loader}:runGameTestServer"], Path(f"build/gametest-{loader}.log"))


def build_main():
    run(PYTHON, "scripts/check-mojang.py", "--warn-on-revision")
    run(*GRADLE, "verifyAll", "build", "test", ":packages:runner-cli:runnerJar")
    run(PYTHON, "-m", "compileall", "-q", "scripts")
    for test in ("trace", "prepare-production", "check-mojang", "drive-jei-mekanism", "ci"):
        run(PYTHON, f"scripts/test-{test}.py")
    run(PYTHON, "scripts/generate-preset-suites.py", "--server", "dedicated")


def install_rendering_tools():
    run("sudo", "apt-get", "update", "-qq")
    run("sudo", "apt-get", "install", "-y", "mesa-vulkan-drivers", "vulkan-tools", "mesa-utils", "xvfb", "xauth")
    run(*XVFB, "glxinfo", "-B", env=dict(os.environ, LIBGL_ALWAYS_SOFTWARE="true"))


def scenarios(runner, loader, prefix, paths, env):
    for path in paths:
        flags = ["--test-mod"] if path.startswith("examples/test-mod/") else []
        run(*XVFB, "java", "-jar", runner, "run", "--loader", loader, "--headless", *flags,
            "--scenario", f"packages/scenario/{path}.json", "--run-id", f"{prefix}-{loader}-{Path(path).name}",
            env=env)


def check_bridge120(runner):
    env = dict(os.environ, MCE2E_MINECRAFT="1.20.1", LIBGL_ALWAYS_SOFTWARE="true")
    for loader in LOADERS:
        scenarios(runner, loader, "ci-120", (
            "1.20.1/integrated", "1.20.1/dedicated", "1.20.1/tick-freeze", "1.20.1/recipe",
        ), env)
        run(*XVFB, "java", "-jar", runner, "run-suite", "--loader", loader, "--headless",
            "--suite", "packages/scenario/1.20.1/suite.json", "--run-id", f"ci-120-{loader}-suite", env=env)
        run(*XVFB, PYTHON, "scripts/check-drive120.py", "--loader", loader, env=env)
    run(PYTHON, "scripts/check-production.py", "--minecraft", "1.20.1")


def check_main(runner):
    drivers = sorted(Path("/usr/share/vulkan/icd.d").glob("lvp_icd*.json"))
    if not drivers or not drivers[0].is_file():
        raise FileNotFoundError("Missing Lavapipe Vulkan ICD")
    production = dict(os.environ, VK_DRIVER_FILES=str(drivers[0]))
    vulkan = dict(production, JAVA_TOOL_OPTIONS="-Drenderpearl.vulkan.allowcpudevice=true", SDL_VIDEODRIVER="x11")
    run(*XVFB, "vulkaninfo", "--summary", env=vulkan)
    for loader in LOADERS:
        scenarios(runner, loader, "ci", (
            "examples/smoke/title-screen", "examples/test-mod/gametest-integrated",
            "examples/test-mod/gametest-dedicated",
        ), vulkan)
    opengl = dict(os.environ, MCE2E_MINECRAFT="1.21.1", LIBGL_ALWAYS_SOFTWARE="true")
    for loader in LOADERS:
        scenarios(runner, loader, "ci-121", (
            "examples/smoke/title-screen", "1.21.1/integrated", "1.21.1/dedicated",
            "1.21.1/packs-integrated", "1.21.1/packs-dedicated", "1.21.1/render-menu",
            "examples/test-mod/machine-integrated",
        ), opengl)
    run(PYTHON, "scripts/check-production.py", "--minecraft", "26.4.1", "1.21.1", env=production)


def main():
    parser = argparse.ArgumentParser(description="Run one Ubuntu CI track, including apt installation of Mesa and Xvfb.")
    parser.add_argument("--track", choices=("main", "bridge120"), required=True)
    args = parser.parse_args()
    build, check = (build_main, check_main) if args.track == "main" else (build_bridge120, check_bridge120)
    build()
    install_rendering_tools()
    runner, = Path("packages/runner-cli/build/libs").glob("runner-cli-*-all.jar")
    check(str(runner))


if __name__ == "__main__":
    main()
