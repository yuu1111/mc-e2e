import hashlib
import importlib.util
import io
import json
import os
import sys
import unittest
from contextlib import redirect_stdout
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch

script = Path(__file__).with_name("prepare-production.py")
spec = importlib.util.spec_from_file_location("production", script)
production = importlib.util.module_from_spec(spec)
spec.loader.exec_module(production)


class ProductionClientTest(unittest.TestCase):
    def test_verified_fabric_launch_is_isolated_and_rejects_modified_api(self):
        profile = {
            "id": "fabric-client",
            "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient",
            "arguments": {"jvm": ["-Dexample= value "], "game": []},
            "libraries": [{"name": "net.fabricmc:fabric-loader:1", "url": "https://loader/"}],
        }
        jar = b"client"
        artifact = {"url": "https://game/client", "sha1": hashlib.sha1(jar).hexdigest()}
        manifest = json.dumps({
            "downloads": {"client": artifact},
            "assetIndex": {"id": "42"},
            "libraries": [{"name": "linux", "rules": [{"action": "allow", "os": {"name": "linux"}}]}],
        }).encode()
        canonical = json.dumps(profile, sort_keys=True, separators=(",", ":")).encode()

        def download(url, **kwargs):
            if url.endswith("/profile/json"):
                return io.BytesIO(json.dumps(dict(profile, time="now", releaseTime="then")).encode())
            if url.startswith("https://piston-meta.mojang.com/"):
                return io.BytesIO(manifest)
            if url.startswith(production.FABRIC_MAVEN + "net/fabricmc/fabric-api/"):
                return io.BytesIO(b"api")
            return io.BytesIO({"https://game/client": jar,
                               "https://loader/net/fabricmc/fabric-loader/1/fabric-loader-1.jar": b"loader"}[url])

        with TemporaryDirectory() as folder:
            root = Path(folder) / "Fabric client"
            with (
                patch.multiple(production, FABRIC_ROOT=root, BASE_SHA1=hashlib.sha1(manifest).hexdigest(),
                               FABRIC_PROFILE_SHA256=hashlib.sha256(canonical).hexdigest(),
                               FABRIC_LOADER_SHA256=hashlib.sha256(b"loader").hexdigest(),
                               FABRIC_API_SHA256=hashlib.sha256(b"api").hexdigest()),
                patch.object(production, "assets_root", return_value=Path(folder)),
                patch("urllib.request.urlopen", side_effect=download),
                patch.object(sys, "argv", [str(script), "--loader", "fabric"]),
                patch("platform.system", return_value="Windows"),
                patch("platform.machine", return_value="AMD64"),
                patch("shutil.which", return_value="java"),
                patch("subprocess.run") as java,
                redirect_stdout(io.StringIO()),
            ):
                java.return_value.returncode = 0
                java.return_value.stdout = b'openjdk version "25"'
                production.main()
                lines = (root / "client.args").read_text(encoding="utf-8").splitlines()
                args = [json.loads(line) for line in lines]
                self.assertIn("-Dexample= value ", args)
                self.assertIn(profile["mainClass"], args)
                classpath = args[args.index("-cp") + 1].split(os.pathsep)
                self.assertEqual([Path(p).read_bytes() for p in classpath], [b"loader", jar])
                self.assertTrue(all(Path(p).is_relative_to(root) for p in classpath))
                api, = [Path(arg.split("=", 1)[1]) for arg in args if arg.startswith("-Dfabric.addMods=")]
                self.assertEqual(api.read_bytes(), b"api")
                api.write_bytes(b"tampered")
                with self.assertRaisesRegex(ValueError, "Hash mismatch"):
                    production.main()


if __name__ == "__main__":
    unittest.main()
