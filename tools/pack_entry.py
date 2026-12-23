# SPDX-License-Identifier: AGPL-3.0-only
# Adapted from RedefineNCM_NPatch contributors' integration tools; see THIRD_PARTY_NOTICES.md.
"""Build a RedefineBili integration APK from the pinned official host with LSPosed build 876.

Keep the official package ID and use embedded mode with signature bypass disabled. The
release module and the final APK use the same independent signing certificate. The host
APK is left untouched; its exact bytes are embedded as origin.apk. This tool never installs it.
"""

import argparse
import base64
import hashlib
import json
import os
import re
import shutil
import struct
import subprocess
import sys
import tempfile
from dataclasses import dataclass
from pathlib import Path
from zipfile import ZIP_STORED, ZipFile


ROOT = Path(__file__).resolve().parents[1]
WORK = ROOT / ".local/integration"
LSPOSED_SHA = "3131020aa5c78485bf6a6671d2d20d938a82a67b77830583b5a1c0277a46df32"
HOST = "tv.danmaku.bili"
VERSION = "9.24.0"
CODE = "9240300"
OFFICIAL_SHA = "640808d91a9b8c51efe9056a984cddba3a67a99e2509dce52eb6b91dc0c1d09d"
HOST_CERT = "93ba270f5521139ecafe4bb638ac5b1198bc548f62d9fd8f8580a079faf5910e"
MODULE = "com.redstar.redefinebili"
LABEL = "RedefineBili"
RELEASE = "0.2.0"
HOST_FACTORY = "com.bilibili.lib.tribe.core.internal.TribeAppComponentFactory"
BOOTSTRAP_FACTORY = "top.nkbe.npatch.metaloader.LSPAppComponentFactoryStub"
ASSETS = "assets/npatch/"
DEX = re.compile(r"classes(?:[2-9]|[1-9][0-9]+)?\.dex\Z")
EXE = ".exe" if os.name == "nt" else ""


@dataclass(frozen=True)
class Profile:
    version: str
    code: str
    target: str
    host: Path
    digest: str
    cert: str
    # Signature-bypass policy. The official 9.24.0 host passes with bypass disabled.
    bypass: int = 0
    hide_libs: bool = False
    keep_signature: bool = False


DEFAULT_PROFILE = "official-original"
PROFILES = {
    DEFAULT_PROFILE: Profile(VERSION, CODE, HOST, WORK / "official.apk", OFFICIAL_SHA, HOST_CERT),
}


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def sha(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def tool_home(local, *envs):
    if local.is_dir():
        return local
    return next((Path(os.environ[key]).resolve() for key in envs if os.environ.get(key)), local)


def check_origin(apk, entry, host):
    # The signed original is stored with other ZIP records linked into it. Reading the whole APK
    # through zipfile would reject that overlap; compare the bounded stored bytes instead.
    require(entry.compress_type == ZIP_STORED and entry.file_size == entry.compress_size == host.stat().st_size,
            "Unexpected embedded original APK entry")
    with apk.open("rb") as outer, host.open("rb") as original:
        outer.seek(entry.header_offset)
        header = outer.read(30)
        require(header[:4] == b"PK\x03\x04", "Invalid embedded original APK header")
        name_len, extra_len = struct.unpack_from("<HH", header, 26)
        require(outer.read(name_len) == entry.filename.encode(), "Embedded original APK name mismatch")
        outer.seek(extra_len, 1)
        while chunk := original.read(1024 * 1024):
            require(outer.read(len(chunk)) == chunk, "Embedded original APK changed")


def classes(data):
    """Read definitions, not references: the API must not be defined again by the module."""
    require(len(data) >= 112 and data[:4] == b"dex\n", "Expected standard DEX")
    ns, strings, nt, types = struct.unpack_from("<4I", data, 56)
    count, defs = struct.unpack_from("<2I", data, 96)
    require(strings + 4 * ns <= len(data) and types + 4 * nt <= len(data) and defs + 32 * count <= len(data),
            "Invalid DEX tables")

    def word(offset):
        return struct.unpack_from("<I", data, offset)[0]

    for i in range(count):
        t = word(defs + 32 * i)
        require(t < nt, "Invalid DEX type index")
        s = word(types + 4 * t)
        require(s < ns, "Invalid DEX string index")
        offset = word(strings + 4 * s)
        for _ in range(5):
            require(offset < len(data), "Truncated DEX string")
            end_of_length = data[offset] < 128
            offset += 1
            if end_of_length:
                break
        yield data[offset:data.index(b"\0", offset)]


def check_classpaths(host, lsposed, module):
    with ZipFile(host) as original, ZipFile(lsposed) as cli, ZipFile(module) as embedded:
        dex_names = {n for n in original.namelist() if DEX.fullmatch(n)}
        order = ["classes.dex"] + [f"classes{i}.dex" for i in range(2, len(dex_names) + 1)]
        require(dex_names == set(order), "Host multidex entries are not contiguous")
        require(len(original.namelist()) == len(set(original.namelist())), "Duplicate host archive entries")
        require(not any(n.startswith(ASSETS) for n in original.namelist()), "Host already contains an LSPosed runtime")
        meta = set(classes(cli.read(ASSETS + "metaloader.bin")))
        loader = set(classes(cli.read(ASSETS + "loader.bin")))
        require(b"Lio/github/libxposed/api/XposedModule;" in loader, "Missing LSPosed module API")
        definitions = {c for n in embedded.namelist() if DEX.fullmatch(n) for c in classes(embedded.read(n))}
        require(not (meta | loader) & definitions, "LSPosed/module class name conflict")
        reserved = meta | loader | definitions
        host_digests = {}
        for name in order:
            dex = original.read(name)
            for cls in classes(dex):
                if cls in reserved:
                    raise SystemExit(f"Host/LSPosed/module class name conflict in {name}")
            host_digests[name] = hashlib.sha256(dex).digest()
        return host_digests, f"classes{len(order) + 1}.dex"


class Builder:
    def __init__(self, tmp, password):
        self.tmp = tmp
        self.bt = tool_home(ROOT / ".local/sdk", "ANDROID_HOME", "ANDROID_SDK_ROOT") / "build-tools/37.0.0"
        jdk = tool_home(WORK / "jdk21", "JAVA21_HOME", "JAVA_HOME")
        java = jdk / "bin" / ("java" + EXE)
        javac = jdk / "bin" / ("javac" + EXE)
        require(java.is_file() and javac.is_file(), f"Missing JDK 21: {jdk}")
        require((self.bt / ("aapt2" + EXE)).is_file(), f"Missing Android Build Tools 37.0.0: {self.bt}")
        self.java = [str(java), f"-Djava.io.tmpdir={tmp}", "-Duser.language=en", "-Dfile.encoding=UTF-8"]
        self.javac = str(javac)
        self.password = password
        self.env = dict(os.environ, TMP=str(tmp), TEMP=str(tmp), TMPDIR=str(tmp),
                        PATH=str(self.bt) + os.pathsep + os.environ.get("PATH", ""))
        self.env.pop("REDEFINEBILI_STORE_PASS", None)

    def run(self, *args, sensitive=False):
        env = dict(self.env)
        if sensitive:
            env["REDEFINEBILI_STORE_PASS"] = self.password
        result = subprocess.run(args, cwd=self.tmp, env=env, stdin=subprocess.DEVNULL,
                                capture_output=True)
        if result.returncode:
            detail = "" if sensitive else (result.stdout + result.stderr).decode("utf-8", "replace")[-1800:]
            raise SystemExit(f"{Path(args[0]).name} failed ({result.returncode}). {detail}")
        return result.stdout

    def badging(self, path):
        return self.run(self.bt / ("aapt2" + EXE), "dump", "badging", path).decode("utf-8", "replace")

    def signers(self, path):
        verified = self.run(*self.java, "-jar", self.bt / "lib/apksigner.jar", "verify", "--verbose",
                            "--print-certs", path).decode("utf-8", "replace")
        return set(re.findall(r"(?i)signer(?: #\d+)?:? certificate SHA-256 digest: ([0-9a-f]{64})", verified))

    def check_apk(self, path, label, profile):
        info = self.badging(path)
        package = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", info)
        require(package, f"Unexpected {label} package")
        expected = {"host": HOST, "module": MODULE, "output": profile.target}[label]
        require(package[1] == expected, f"Wrong {label} package")
        if label == "module":
            require(package[3] == RELEASE, f"Wrong {label} version")
        else:
            require(package[2] == profile.code and package[3] == profile.version, f"Wrong {label} version")
        return info, package

    def manifest(self, path):
        tree = self.run(self.bt / ("aapt2" + EXE), "dump", "xmltree", path, "--file", "AndroidManifest.xml")
        result, stack = [], []
        for line in tree.decode("utf-8", "replace").splitlines():
            tag = re.match(r"^( *)E: (\S+)", line)
            if tag:
                depth = len(tag[1])
                while stack and stack[-1][0] >= depth:
                    stack.pop()
                result.append((stack[-1][1] if stack else "", tag[2], {}))
                stack.append((depth, tag[2]))
            else:
                attr = re.match(r"^\s*A: (?:http://schemas.android.com/apk/res/android:)?(\w+)(?:\(0x\w+\))?=(.*)", line)
                if attr:
                    result[-1][2][attr[1]] = attr[2].split(" (Raw: ", 1)[0].strip('"')
        return result


def verify_config(config, profile):
    require(isinstance(config, dict), "Expected a JSON object for the LSPosed config")
    require(config.get("newPackage") == profile.target == HOST, "Expected the official package ID")
    level = config.get("sigBypassLevel")
    require(type(level) is int and level == profile.bypass,
            f"Expected signature bypass level {profile.bypass}")
    require(config.get("appComponentFactory") == HOST_FACTORY,
            "Expected the original host appComponentFactory in the loader config")
    require(all(config.get(flag) is False for flag in (
        "debuggable", "useManager", "outputLog", "injectProvider", "useMicroG",
        "overrideVersionCode", "overrideTargetSdk", "usesCleartextTraffic")),
        "Unexpected runtime settings")
    require(config.get("hideLibs") is profile.hide_libs,
            "Unexpected hideLibs setting for this profile")
    signature = config.get("originalSignature")
    if profile.keep_signature:
        require(isinstance(signature, str) and signature, "Expected the embedded original signature")
    else:
        require(signature is None, "Unexpected signature-bypass field for embedded mode")
    core = config.get("lspConfig")
    core_level = core.get("sigBypassLevel") if isinstance(core, dict) else None
    require(type(core_level) is int and core_level == 0,
            "Expected signature bypass to be disabled in the runtime core too")


def verify_official_manifest(host, stage, final, config):
    require(stage == final, "Signing must not rewrite the staged manifest")
    bootstrap_meta = {
        "xposedmodule": "true", "xposeddescription": "NPatch Embed LoadedModule", "xposedminversion": "93",
    }
    bootstrap_names = {"npatch", *bootstrap_meta}

    def is_bootstrap(node):
        return node[:2] == ("application", "meta-data") and node[2].get("name") in bootstrap_names

    require(not any(is_bootstrap(node) for node in host), "Host already contains module bootstrap metadata")
    expected = []
    app_count = sdk_count = 0
    for parent, tag, original in host:
        attrs = dict(original)
        if parent == "manifest" and tag == "uses-sdk":
            sdk_count += 1
            attrs["minSdkVersion"] = str(max(28, int(attrs["minSdkVersion"])))
        elif parent == "manifest" and tag == "application":
            app_count += 1
            require(attrs.get("appComponentFactory") == HOST_FACTORY, "Unexpected original host component factory")
            attrs.update(label=LABEL, debuggable="false", appComponentFactory=BOOTSTRAP_FACTORY)
        expected.append((parent, tag, attrs))
    require(app_count == sdk_count == 1, "Expected one application and uses-sdk element")
    require(expected == [node for node in final if not is_bootstrap(node)],
            "Official manifest changed outside the LSPosed bootstrap")
    metadata = [attrs for parent, tag, attrs in final if is_bootstrap((parent, tag, attrs))]
    require(len(metadata) == len(bootstrap_names) and
            all(set(attrs) == {"name", "value"} for attrs in metadata), "Unexpected bootstrap metadata")
    values = {attrs["name"]: attrs["value"] for attrs in metadata}
    encoded = values.pop("npatch", None)
    require(encoded is not None and values == bootstrap_meta, "Unexpected bootstrap metadata")
    require(json.loads(base64.b64decode(encoded, validate=True)) == config,
            "Manifest and embedded loader configs differ")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--lsposed-jar", type=Path, default=WORK / "jar-v1.1.0-876-release.jar",
                        help="LSPosed build-876 JAR (SHA-256 " + LSPOSED_SHA + ")")
    parser.add_argument("--profile", choices=tuple(PROFILES), default=DEFAULT_PROFILE,
                        help="Official 9.24.0 host with its original package ID (default)")
    parser.add_argument("--host", type=Path, help="Override the local host path; its pinned SHA-256 must still match")
    parser.add_argument("--module", type=Path, default=WORK / f"RedefineBili-{RELEASE}-module-release.apk")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--keystore", type=Path, default=ROOT / ".local/signing/release.p12")
    parser.add_argument("--alias", default="redefinebili")
    parser.add_argument("--overwrite", action="store_true")
    args = parser.parse_args()

    password = os.environ.get("REDEFINEBILI_STORE_PASS")
    require(password, "Set REDEFINEBILI_STORE_PASS for the signing keystore")
    profile = PROFILES[args.profile]
    lsposed = args.lsposed_jar.resolve()
    host = (args.host or profile.host).resolve()
    module = args.module.resolve()
    key = args.keystore.resolve()
    output = args.output.resolve()
    require(lsposed.is_file() and sha(lsposed) == LSPOSED_SHA, f"Expected LSPosed build-876 JAR: {lsposed}")
    require(host.is_file() and sha(host) == profile.digest,
            f"Expected pinned {args.profile} {profile.version} host APK (SHA-256 {profile.digest}): {host}")
    require(module.is_file(), f"Missing module APK: {module}")
    require(key.is_file(), f"Missing signing keystore: {args.keystore}")
    require(output not in (lsposed, host, module, key), "Output cannot replace an input")
    require(not output.exists() or args.overwrite, f"Refusing to overwrite {output}; use --overwrite")
    output.parent.mkdir(parents=True, exist_ok=True)
    WORK.mkdir(parents=True, exist_ok=True)

    with tempfile.TemporaryDirectory(dir=WORK, prefix="entry-") as tmp_name:
        tmp = Path(tmp_name)
        builder = Builder(tmp, password)
        host_info, _ = builder.check_apk(host, "host", profile)
        require("application-debuggable" not in host_info and "arm64-v8a" in host_info, "Unexpected host build")
        require(builder.signers(host) == {profile.cert}, "Unexpected host signing certificate")

        module_info, _ = builder.check_apk(module, "module", profile)
        require("application-debuggable" not in module_info, "Release module must not be debuggable")
        builder.run(sys.executable, "-B", ROOT / "tools/check_module.py", module)
        module_signers = builder.signers(module)
        require(len(module_signers) == 1, "Expected one module signing certificate")
        require(module_signers != {profile.cert},
                "Module must use an independent signing certificate from the host")
        host_digests, bootstrap = check_classpaths(host, lsposed, module)

        stage = tmp / "stage"
        stage.mkdir()
        # At level 0, build 876 loads the installed APK, not its cached origin. Use the CLI's
        # visible bootstrap and keep every host DEX rather than dropping them in entry-hook mode.
        builder.run(*builder.java, "-jar", lsposed, "--sigbypasslv", "0", "--outputLog", "false", "--injectdex",
                     "--embed", module, "--name", LABEL,
                     "--npatch-keystore", "--output", stage, host)
        staged = list(stage.glob("*.apk"))
        require(len(staged) == 1, "Expected one LSPosed stage APK")

        classes = tmp / "tools"
        classes.mkdir()
        cp = os.pathsep.join(map(str, [classes, lsposed]))
        builder.run(builder.javac, "-proc:none", "-encoding", "UTF-8", "-cp", cp,
                    "-d", classes, ROOT / "tools/IntegrationEntry.java")
        final = tmp / "signed.apk"
        builder.run(*builder.java, "-cp", cp, "IntegrationEntry", host, staged[0], final,
                    key, args.alias, bootstrap, sensitive=True)

        output_info, _ = builder.check_apk(final, "output", profile)
        require("application-debuggable" not in output_info, "Output must not be debuggable")
        require("launchable-activity: name='tv.danmaku.bili.MainActivityV2'" in output_info,
                "Expected the original launcher activity")
        require("application-label:'" + LABEL + "'" in output_info,
                "Expected the independent launcher label")
        require(builder.signers(final) == module_signers, "Output signer differs from module signer")
        with ZipFile(final) as z, ZipFile(staged[0]) as staged_zip:
            names = set(z.namelist())
            require(len(names) == len(z.namelist()), "Duplicate ZIP entries")
            require(z.read("AndroidManifest.xml") == staged_zip.read("AndroidManifest.xml"),
                    "Staged binary manifest was rewritten")
            require({n for n in names if DEX.fullmatch(n)} == set(host_digests) | {bootstrap},
                    "Expected unmodified host DEX followed by a single bootstrap DEX")
            require(ASSETS + "so/arm64-v8a/libnpatch.so" in names, "Missing LSPosed Arm64 runtime")
            for name, digest in host_digests.items():
                require(hashlib.sha256(z.read(name)).digest() == digest, f"Embedded host DEX changed: {name}")
            with ZipFile(lsposed) as cli:
                require(z.read(bootstrap) == cli.read(ASSETS + "metaloader.bin"), "Unexpected bootstrap DEX")
                require(z.read(ASSETS + "loader.bin") == cli.read(ASSETS + "loader.bin"), "Unexpected runtime loader")
            config = json.loads(z.read(ASSETS + "config.json"))
            verify_config(config, profile)
            embedded_name = ASSETS + "modules/" + MODULE + ".apk"
            require({n for n in names if n.startswith(ASSETS + "modules/")} == {embedded_name},
                    "Expected exactly one embedded module")
            embedded = z.read(embedded_name)
            require(hashlib.sha256(embedded).hexdigest() == sha(module), "Embedded module changed")
            check_origin(final, z.getinfo(ASSETS + "origin.apk"), host)

        verify_official_manifest(builder.manifest(host), builder.manifest(staged[0]), builder.manifest(final), config)
        builder.run(builder.bt / ("zipalign" + EXE), "-c", "4", final)

        shutil.copy2(final, output)
        print(f"PASS: LSPosed build-876 APK with {len(host_digests)} intact host DEX entries written to", output)
        print("package", profile.target, profile.version, profile.code, flush=True)
        print("sha256", sha(output), flush=True)
        print("signer", next(iter(module_signers)), flush=True)
        print("Signer differs from the source APK; the result cannot update that installed signer.", flush=True)


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError) as error:
        raise SystemExit(f"Integration build failed: {error}") from None
