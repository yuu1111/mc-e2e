import argparse
import json
from pathlib import Path

PRESETS = ("normal", "flat", "void", "large_biomes", "amplified")
MODES = ("survival", "creative", "hardcore", "adventure", "spectator")


def write_json(path: Path, data: dict | list) -> str:
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8", newline="\n")
    return path.as_posix()


def generate_case(directory: Path, server: str, preset: str, mode: str) -> str:
    name = f"{preset}-{mode}"
    hardcore = mode == "hardcore"
    difficulty = "hard" if hardcore else "normal"
    actual_mode = "survival" if hardcore else mode
    fixture = {
        "name": name,
        "source": "new",
        "worldName": name,
        "generation": {
            "seed": 1234567890,
            "worldType": preset,
            "structures": False,
            "bonusChest": False,
            "gameMode": mode,
            "difficulty": difficulty,
            "allowCheats": True,
        },
        "runtime": {
            "tickFreeze": True,
            "commands": ["fill -3 249 -3 3 249 3 minecraft:stone"],
            "player": {"position": {"x": 0.5, "y": 250, "z": 0.5}},
        },
    }
    assertion = {
        "action": "assertState",
        "client": {"inWorld": True},
        "server": {
            "worldType": preset,
            "defaultGameMode": actual_mode,
            "hardcore": hardcore,
            "difficulty": difficulty,
            "players": [{"gameMode": actual_mode}],
        },
    }
    scenario = {
        "name": name,
        "server": server,
        "fixture": write_json(directory / f"{name}-fixture.json", fixture),
        "steps": [assertion],
    }
    return write_json(directory / f"{name}.json", scenario)


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate preset and game mode suites.")
    parser.add_argument("--server", choices=("integrated", "dedicated"), default="integrated")
    server = parser.parse_args().server
    directory = Path("artifacts") / f"presets-{server}"
    directory.mkdir(parents=True, exist_ok=True)
    for preset in PRESETS:
        cases = [generate_case(directory, server, preset, mode) for mode in MODES]
        write_json(directory / f"{preset}-suite.json", cases)


if __name__ == "__main__":
    main()
