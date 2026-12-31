import os
from pathlib import Path
from typing import NamedTuple

REPO = Path(__file__).resolve().parents[2]
MULTIVER = Path(os.environ.get("ORG_GRADLE_PROJECT_multiverRoot", REPO.parent / "mc-multiver"))
CATALOG = MULTIVER / "packages/plugin/src/main/resources/io/github/yuu1111/mcmultiver/minecraft.properties"
VERSIONS = dict(line.strip().split("=", 1) for line in CATALOG.read_text(encoding="utf-8").splitlines()
                if line.strip() and not line.lstrip().startswith(("#", "!")))
FABRIC_LOADER = VERSIONS["fabric.loader"]
FABRIC_MAVEN = "https://maven.fabricmc.net/"
FABRIC_LOADER_SHA256 = "d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad"


class Release(NamedTuple):
    minecraft: str
    base_sha1: str
    installer_sha256: str
    profile_sha1: str
    api_sha256: str = ""
    fabric_profile_sha256: str = ""
    server_profile_sha256: str = ""
    intermediary_sha256: str = ""
    api_distribution: str = ""
    forge_game_test: bool = True
    game_test: bool = True

    @property
    def java(self) -> int:
        return int(VERSIONS[f"{self.minecraft}.java"])

    @property
    def fabric_api(self) -> str:
        return VERSIONS[f"{self.minecraft}.fabricApi"]

    @property
    def forge_loader(self) -> str:
        return VERSIONS[f"{self.minecraft}.forgeLoader"]

    @property
    def loaders(self) -> tuple[str, ...]:
        if self.minecraft in ("1.10.2", "1.11.2", "1.12.2", "1.13.2"):
            return (self.forge_loader,)
        return self.forge_loader, "fabric"

    @property
    def uses_forge_gradle(self) -> bool:
        return f"{self.minecraft}.forgeGradle" in VERSIONS

    @property
    def launch_wrapper(self) -> bool:
        return VERSIONS.get(f"{self.minecraft}.launchWrapper") == "true"

    @property
    def embedded_universal(self) -> bool:
        return self.minecraft in ("1.10.2", "1.11.2")

    @property
    def forge_build_directory(self) -> Path:
        if self == CURRENT:
            return REPO / "build/packages/agent-client"
        return REPO / "build/packages" / self.minecraft / self.forge_loader

    @property
    def module(self) -> list[str]:
        return VERSIONS[f"{self.minecraft}.forgeModule"].split(":")

    @property
    def group_path(self) -> str:
        return self.module[0].replace(".", "/")

    @property
    def forge_version(self) -> str:
        return self.module[2]

    @property
    def forge_artifact(self) -> str:
        return self.module[1]

    @property
    def forge_profile(self) -> str:
        if self.embedded_universal:
            return f"{self.minecraft}-forge{self.forge_version}"
        if self.forge_artifact == "forge":
            return self.forge_version.replace("-", "-forge-", 1)
        return f"neoforge-{self.forge_version}"

    def root(self, loader: str) -> Path:
        suffix = "-fabric" if loader == "fabric" else ""
        if self.minecraft != CURRENT.minecraft:
            suffix += "-" + self.minecraft
        return REPO / "artifacts" / ("production" + suffix)


CURRENT = Release(
    "26.4.1", "9e644161ef390571bf01f72f722d6a428aedbbfd",
    "48b18a9dc94dc87e201bd9b8f3db4207efe09640c05c321e8ce7d0b87014c2df",
    "c4f0965ecef9d202ce82988584403706596d8d9c",
    "f12968c58ba86ada3840f3cab59db7e695974498b7aa85f7b8c759201a1f977b",
    "f1584f648c8beba6409d19561a64696b9452a6f085383edaaaaf54d6ab714621",
    "266f2ab087116e4e40e4bffb984711503d3eafd84e41dd33a3e6b23e1a59ff66",
)
MC_1_21_1 = Release(
    "1.21.1", "46a0d7e24a0c94496e0390bbe6e6c416d1ee16be",
    "055acc0e97ab089923f47359a3d1395e11a5e571fe152ace0af1f27745d3696c",
    "733647e2fa285d4960626d09bb75fb2749810683",
    "45eaea339da225d036151f1781566fd57359679f565e4677e040e448617db86d",
    "700c0bd619805246f3146c7cccbcae6e822f403e45cea99ece1b4e65812128b4",
    "d0fc7f7b42d492260bc247e87d5f989b5ee1c6dc01dad44a2c418fe36c372e8f",
    "6059157dfb4a536ec151697004f74f6004b7d346b289c2f89849e0e585aa36fa",
)
MC_1_20_1 = Release(
    "1.20.1", "1b7bc59c96a8f0461b9adc15cbe7d3985b2d6004",
    "c1ea1c3be532c4444004efd7f9cc71e1590d010ff44845b93effba61e3bd1526",
    "18e149830d498b5137259861e07c0c87f69a85f1",
    "a3800ddf4f17e659702a3dd3df7cf8422d7362be257bbe56770b530487f682ca",
    "df9679415b86b7ba669c07a7049f835333e19d1dc3ac7042f6d5aa82b4353f23",
    "ea99befee8c5a8552893e50ed7dfc6be4539e50a713059fc3fc025645eb7f3a9",
    "caa3fd87dd353fc826a109a2d16f886d6519b47422e3a77cfa0ba8be5829a21e",
)
MC_1_19_2 = Release(
    "1.19.2", "9ffd2bd611f007a11d9f1429f74b3d01bb8e84eb",
    "4869e60456321e99eb5120ae39171c382c27a05858cdfd4b90ff123e3750e681",
    "d1a543f2917ce6335c5d91724c3addc4ed008d7f",
    "0fc62744a38f629fe0840893713e6a111ed1263719f93e499c990688811824ec",
    "84c06f6416ee0edbff26908d65ffd654cacc9eff3ac37b7144f093c80e9c082f",
    "2396edfc28ac8a80cbb9fa6f6fb86e8d4c0127a9833867712e237c288729f803",
    "a98525d120f1fca94c224253ebf6f0206a0e401f1797139c40977cc6bdf58e07",
)
MC_1_18_2 = Release(
    "1.18.2", "1a561f13f2d007d968f01636e726bbb5aabbf01f",
    "dcff493f6c2212bdf6ae087f98029cd317a79759ab1009dce23e63e7dba0e216",
    "42f08586622d91cd9e0c5613bb4118ebb9099038",
    "6f822fb5aa481b4a6c1cfb8612bbfecc62a58e69d2c792f61a0eafa580e75999",
    "2cfff2b3a7543bccc30196918c71c97f6980f920783da150a4c192646fc579fd",
    "afbf434b74088e550e38691265f28431279cd8a13aa0ba9cb5512c9e96e2743e",
    "c81ff5f544881baa84eb5b04720805bb9fed40494715688fc881655cdf4b352e",
    api_distribution="https://cdn.modrinth.com/data/P7dR8mSH/versions/qk28POfr/",
)


MC_1_17_1 = Release(
    "1.17.1", "e0e7ab5ed6f55bbd874ef95be3c9356d67e64b57",
    "31f2319b1b9ca491aaccc020887240f8524a4ff2a8e0f8b795e17e889cbc043b",
    "467c121577844bc7be7bf2f6c313fb5489bf60d3",
    "5c3358a724d1bb66c21f02ac29d63b665641b556a6f982240d00547427f452fe",
    "ce502487d5df21867f4480d94573556ae44434e37aea53c1339341d419499460",
    "0050d4c3bbe9e74a50fd882411fb9a2b1d1131f0b7dcbe2562c5e70316374e1e",
    "5e2c014969682e99b5d0b79c8f2eeb7ae204703e3f51c7cc2d6b19f548647080",
    api_distribution="https://cdn.modrinth.com/data/P7dR8mSH/versions/0.46.1%2B1.17/",
    forge_game_test=False,
)
MC_1_16_5 = Release(
    "1.16.5", "fba9f7833e858a1257d810d21a3a9e3c967f9077",
    "53b73dbbcc486f38726e76ce923b13381044984c83c762847c7193340f97130f",
    "2f8050c2d423a74e7361902224e0231810ce2b5b",
    "3df8dd503f35aa0ac9fab8ad9f9a369fdfd0b1ab544af19a3d626d948fb4586c",
    "c6d29b17621f2719433b845a4a14c2de20e7504b7ac760ca07915863b702e77e",
    "60ae50138e9d773c876d800a48a8537b16dce95d9b125419aca0659145b211a2",
    "81ce6ae1ac18393416227a0afb805b1923b88a3aed308966ccc3f1badf61d4e2",
    api_distribution="https://cdn.modrinth.com/data/P7dR8mSH/versions/0.42.0%2B1.16/",
    forge_game_test=False,
    game_test=False,
)
MC_1_15_2 = Release(
    "1.15.2", "e9d0adb8f642abe422909ede50f651b2b58a3573",
    "84fd49a743978421b26f62ac78222289fe892a46f996cf11cb5e05b7441a7773",
    "0fb00034d7dbb10657025c6a12a25b930ced6256",
    "9670b45607d2944a1e48e492c3b40f23d5ac871941f08d7d01f1cada0e77c0aa",
    "abb3e0a1f5cb4d52aa55c6b5c4c5bcaf0cc71682d31b061ecea4145ef5039fa0",
    "43b04a2a865f996ae737e261c49f7d54f9b476bb00be79c49955ca6b1524adf2",
    "39733282ac7ea8010506abbec1c143522a812cde1cd4903a0d8b88ced9f64205",
    api_distribution="https://cdn.modrinth.com/data/P7dR8mSH/versions/0.28.5%2B1.15/",
    forge_game_test=False,
    game_test=False,
)
MC_1_14_4 = Release(
    "1.14.4", "be146d5f66a3627ed0a87c234c4d8dde8ab35098",
    "e68a0e2d589b2954c5d109a04b80747ac8c061acabe074db1607f9c2fd7d2ce1",
    "4a3873c9cf96d889d39f005c29512229792e5cce",
    "f5e983854bdda7743628231cf48ec03d9043ee297e4c201587800b9163f8b0ad",
    "66784f2d726a0d4a69142f814e2589d350cb2cd049ef3217e034d8f47202b392",
    "c2dc4ae98d24bf86938d8b5d1bfa4d4a2c58b25c2c0862683eb162dace1a9601",
    "4a04f2966028194e33a45f0ca89b15d4595ecde4f0ac5e845aec46e7f7f3a44f",
    api_distribution="https://cdn.modrinth.com/data/P7dR8mSH/versions/0.28.5%2B1.14/",
    forge_game_test=False,
    game_test=False,
)
MC_1_13_2 = Release(
    "1.13.2", "fa3ddc22146c46bfeb0e9d322c6f83b937e25005",
    "d46cb326e7dc32695084090c8169bb57f32f1c23b801ddb35a336f252e381191",
    "a33d802cc6ab3c85a885246c7b2e43054181cc2f",
    forge_game_test=False,
    game_test=False,
)
MC_1_12_2 = Release(
    "1.12.2", "832d95b9f40699d4961394dcf6cf549e65f15dc5",
    "dbba1cd1bf34a4b82148bac50a6150f63ffcb2d5dc7d88a0508c27fdcff15b76",
    "c54d0e772bd9e4c0ddcf60071a7b63b946175037",
    forge_game_test=False,
    game_test=False,
)
MC_1_11_2 = Release(
    "1.11.2", "fa3f6d94a9fad648ff97d18fd710997261a421e8",
    "00aea3ddf1e78bbb4d5d05e8c22fb3e849de09b47d828e57dad373a16bb8a26f",
    "9552f08b9b2f1a2e0ef0408f374591c8a32fb964",
    forge_game_test=False,
    game_test=False,
)
MC_1_10_2 = Release(
    "1.10.2", "819460dcabf1a2e41b0cf65d342b18ad8dc12281",
    "664393c5a924b8f06cfb953903abcf9fe5e99ecbe6af8c7ea217339c766e519c",
    "a34e4c55020130806d8efafd9469b86e77bc17ff",
    forge_game_test=False,
    game_test=False,
)


def releases() -> dict[str, Release]:
    return {release.minecraft: release for release in (
        CURRENT, MC_1_21_1, MC_1_20_1, MC_1_19_2, MC_1_18_2, MC_1_17_1, MC_1_16_5, MC_1_15_2, MC_1_14_4, MC_1_13_2,
        MC_1_12_2, MC_1_11_2, MC_1_10_2,
    )}


JAVA17_RELEASES = {mc: release for mc, release in releases().items() if release.java == 17}
CLASSIC_RELEASES = {r.minecraft: r for r in (
    MC_1_20_1, MC_1_19_2, MC_1_18_2, MC_1_17_1, MC_1_16_5, MC_1_15_2, MC_1_14_4, MC_1_13_2,
    MC_1_12_2, MC_1_11_2, MC_1_10_2,
)}
