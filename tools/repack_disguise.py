#!/usr/bin/env python3
"""把主线标准 Release APK 就地重打包成伪装包，无需重新跑 Gradle 支线构建。

默认输入:
  ~/.aura-build/Smusic-V2/app/outputs/apk/standard/release/app-standard-release.apk
默认输出到 dist/stages/:
  1. 主线标准 APK 的日期归档副本
  2. 伪装 Apple Music（沿用旧 vivo 支线：com.apple.android.music / Apple Music / versionName 加 -vivo）
  3. 伪装 QQ 音乐（com.tencent.qqmusic / QQ音乐 / versionName 加 -qq）

用法:
  python3 tools/repack_disguise.py
  python3 tools/repack_disguise.py --targets apple        # 只重打包 Apple Music（apple/applemusic 是 vivo 别名）
  python3 tools/repack_disguise.py --targets qq --no-standard-copy
  python3 tools/repack_disguise.py --apk /path/to/app-standard-release.apk --out-dir dist/stages

说明:
  - 使用 apktool 解码时保留原始 DEX（-s），只改 AndroidManifest.xml / apktool.yml 的名称、包名与版本后缀，
    再用 zipalign（16KB 页对齐）与 apksigner 重签，并校验 DEX、Manifest、资源表包名与签名证书。
  - 重打包前的主线代码必须使用运行时 packageName（ColorOsLyricPayload 的 provider、NowPlayingSettings 的默认开关），
    否则 DEX 里的 BuildConfig.APPLICATION_ID 会把旧包名带到伪装包里。
  - 签名优先使用与 app/build.gradle.kts 一致的 release 配置（gradle.properties / 环境变量 / local.properties），
    没有 release keystore 时回落到 ~/.android/debug.keystore（与主线 debug 签名一致，可覆盖安装旧支线包）。
  - QQ 伪装包在 vivo OriginOS 上会走官方合作播放器通道，原子岛请使用主线标准包；QQ 伪装包用于 ColorOS 等系统。
"""

from __future__ import annotations

import argparse
import hashlib
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile
from dataclasses import dataclass
from datetime import date
from pathlib import Path
from typing import NoReturn

REPO_ROOT = Path(__file__).resolve().parents[1]
STANDARD_PACKAGE = "btm.m.alivesmusic"
STANDARD_LABEL = "AliveSmusic"
DEFAULT_APK = (
    Path.home()
    / ".aura-build"
    / REPO_ROOT.name
    / "app"
    / "outputs"
    / "apk"
    / "standard"
    / "release"
    / "app-standard-release.apk"
)


@dataclass(frozen=True)
class Target:
    key: str
    package: str
    label: str
    version_suffix: str
    aliases: tuple[str, ...] = ()


TARGETS: dict[str, Target] = {
    # 兼容旧 vivo 支线命名：包名与名称伪装成 Apple Music，versionName 追加 -vivo。
    "vivo": Target(
        key="vivo",
        package="com.apple.android.music",
        label="Apple Music",
        version_suffix="-vivo",
        aliases=("apple", "applemusic"),
    ),
    "qq": Target(
        key="qq",
        package="com.tencent.qqmusic",
        label="QQ音乐",
        version_suffix="-qq",
        aliases=("qqmusic",),
    ),
}
DEFAULT_TARGETS = ("vivo", "qq")


def info(message: str) -> None:
    print(f"[repack] {message}", flush=True)


def fail(message: str) -> NoReturn:
    print(f"[repack][error] {message}", file=sys.stderr, flush=True)
    raise SystemExit(1)


def run(cmd: list[str], label: str) -> str:
    proc = subprocess.run([str(c) for c in cmd], text=True, capture_output=True)
    if proc.returncode != 0:
        if proc.stdout.strip():
            print(proc.stdout.rstrip(), file=sys.stderr)
        if proc.stderr.strip():
            print(proc.stderr.rstrip(), file=sys.stderr)
        fail(f"{label} 失败（退出码 {proc.returncode}）")
    return (proc.stdout or "") + (proc.stderr or "")


def read_properties(path: Path) -> dict[str, str]:
    props: dict[str, str] = {}
    if not path.is_file():
        return props
    for raw in path.read_text(encoding="utf-8", errors="replace").splitlines():
        line = raw.strip()
        if not line or line.startswith(("#", "!")):
            continue
        if "=" not in line:
            continue
        key, value = line.split("=", 1)
        value = value.strip().replace(r"\:", ":").replace(r"\\", "\\")
        props[key.strip()] = value
    return props


def resolve_targets(spec: str) -> list[Target]:
    resolved: list[Target] = []
    seen: set[str] = set()
    for raw in spec.split(","):
        name = raw.strip().lower()
        if not name:
            continue
        target = TARGETS.get(name)
        if target is None:
            target = next((t for t in TARGETS.values() if name in t.aliases), None)
        if target is None:
            available = ", ".join(list(TARGETS) + [a for t in TARGETS.values() for a in t.aliases])
            fail(f"未知目标 {raw!r}；可用目标: {available}")
        if target.key not in seen:
            seen.add(target.key)
            resolved.append(target)
    if not resolved:
        fail("--targets 不能为空")
    return resolved


def find_apktool() -> list[str]:
    java = shutil.which("java")
    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        candidate = Path(java_home) / "bin" / "java"
        if candidate.is_file():
            java = str(candidate)
    jar_candidates = []
    if os.environ.get("APKTOOL_JAR"):
        jar_candidates.append(Path(os.environ["APKTOOL_JAR"]).expanduser())
    jar_candidates += [
        REPO_ROOT / "tools" / "apktool.jar",
        Path.home() / "apktool_tmp" / "apktool.jar",
    ]
    for jar in jar_candidates:
        if jar.is_file():
            if not java:
                fail(f"找到 apktool jar ({jar})，但找不到 java；请设置 JAVA_HOME 或安装 JDK 21。")
            return [java, "-jar", str(jar)]
    apktool_bin = shutil.which("apktool")
    if apktool_bin:
        return [apktool_bin]
    fail(
        "找不到 apktool：请安装 apktool，或设置 APKTOOL_JAR=/path/to/apktool.jar，"
        "或把 jar 放到 ~/apktool_tmp/apktool.jar。"
    )


def find_android_tools() -> tuple[Path, dict[str, str]]:
    local_props = read_properties(REPO_ROOT / "local.properties")
    sdk = (
        os.environ.get("ANDROID_HOME")
        or os.environ.get("ANDROID_SDK_ROOT")
        or local_props.get("sdk.dir")
        or "/Volumes/AndroidStudio/AndroidSDK"
    )
    build_tools_root = Path(sdk).expanduser() / "build-tools"
    if not build_tools_root.is_dir():
        fail(f"找不到 Android build-tools 目录: {build_tools_root}（请检查 ANDROID_HOME 或 local.properties 的 sdk.dir）")

    def version_key(path: Path) -> tuple[int, ...]:
        nums = [int(x) for x in re.findall(r"\d+", path.name)]
        return tuple(nums + [0] * (4 - len(nums)))[:4]

    for directory in sorted((p for p in build_tools_root.iterdir() if p.is_dir()), key=version_key, reverse=True):
        tools = {name: directory / name for name in ("aapt2", "zipalign", "apksigner")}
        if all(path.is_file() for path in tools.values()):
            return directory, {name: str(path) for name, path in tools.items()}
    fail(f"{build_tools_root} 下没有同时包含 aapt2 / zipalign / apksigner 的 build-tools 版本")


def find_signing_config() -> dict[str, str | bool]:
    local_props = read_properties(REPO_ROOT / "local.properties")
    # app/build.gradle.kts 的读取顺序：gradle property（项目 + 用户目录）→ 环境变量 → local.properties。
    gradle_props = {
        **read_properties(REPO_ROOT / "gradle.properties"),
        **read_properties(Path.home() / ".gradle" / "gradle.properties"),
    }

    def value(key: str, *env_keys: str) -> str | None:
        if gradle_props.get(key, "").strip():
            return gradle_props[key].strip()
        for env_key in env_keys:
            if os.environ.get(env_key, "").strip():
                return os.environ[env_key].strip()
        if local_props.get(key, "").strip():
            return local_props[key].strip()
        return None

    store_file = value("releaseStoreFile", "KEYSTORE_FILE", "RELEASE_STORE_FILE")
    store_password = value("releaseStorePassword", "KEYSTORE_PASSWORD", "RELEASE_STORE_PASSWORD")
    key_alias = value("releaseKeyAlias", "KEY_ALIAS", "RELEASE_KEY_ALIAS")
    key_password = value("releaseKeyPassword", "KEY_PASSWORD", "RELEASE_KEY_PASSWORD")
    if all((store_file, store_password, key_alias, key_password)):
        path = Path(str(store_file)).expanduser()
        if not path.is_absolute():
            # app/build.gradle.kts 中 file(releaseStoreFile) 相对 app 模块目录解析。
            path = (REPO_ROOT / "app" / path).resolve()
        if not path.is_file():
            fail(f"release keystore 不存在: {path}")
        return {
            "store_file": str(path),
            "store_password": str(store_password),
            "key_alias": str(key_alias),
            "key_password": str(key_password),
            "is_debug": False,
        }

    debug_keystore = Path.home() / ".android" / "debug.keystore"
    if not debug_keystore.is_file():
        fail(f"未配置 release 签名，且找不到 debug keystore: {debug_keystore}")
    return {
        "store_file": str(debug_keystore),
        "store_password": "android",
        "key_alias": "androiddebugkey",
        "key_password": "android",
        "is_debug": True,
    }


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def dex_hashes(apk: Path) -> dict[str, str]:
    hashes: dict[str, str] = {}
    with zipfile.ZipFile(apk) as archive:
        for name in sorted(n for n in archive.namelist() if re.fullmatch(r"classes\d*\.dex", n)):
            hashes[name] = hashlib.sha256(archive.read(name)).hexdigest()
    if not hashes:
        fail(f"{apk} 中没有 classes*.dex")
    return hashes


def parse_badging(aapt2: str, apk: Path) -> dict[str, str | None]:
    output = run([aapt2, "dump", "badging", str(apk)], f"aapt2 dump badging ({apk.name})")
    package_line = next((line for line in output.splitlines() if line.startswith("package: ")), None)
    if package_line is None:
        fail(f"aapt2 badging 输出缺少 package 行: {apk}")

    def attr(name: str) -> str | None:
        match = re.search(rf"{name}='([^']*)'", package_line)
        return match.group(1) if match else None

    label = None
    for line in output.splitlines():
        if line.startswith("application-label:"):
            label = line.split(":", 1)[1].strip()
            if len(label) >= 2 and label[0] == label[-1] == "'":
                label = label[1:-1]
            break
    return {
        "package": attr("name"),
        "versionCode": attr("versionCode"),
        "versionName": attr("versionName"),
        "label": label,
    }


def verify_alignment(zipalign: str, apk: Path) -> None:
    run([zipalign, "-c", "-P", "16", "4", str(apk)], f"zipalign 校验 ({apk.name})")


def cert_digest(apksigner: str, apk: Path) -> str:
    output = run([apksigner, "verify", "--print-certs", str(apk)], f"apksigner 校验 ({apk.name})")
    match = re.search(r"Signer #1 certificate SHA-256 digest:\s*([0-9a-fA-F:]+)", output)
    if not match:
        fail(f"无法从 apksigner 输出读取签名证书指纹: {apk}")
    return match.group(1).replace(":", "").lower()


def inspect_manifest(aapt2: str, apk: Path) -> str:
    return run([aapt2, "dump", "xmltree", str(apk), "--file", "AndroidManifest.xml"], f"aapt2 dump xmltree ({apk.name})")


def inspect_resource_package(aapt2: str, apk: Path) -> str | None:
    output = run([aapt2, "dump", "resources", str(apk)], f"aapt2 dump resources ({apk.name})")
    match = re.search(r"(?m)^Package name=(\S+) id=", output)
    return match.group(1) if match else None


def patch_decoded_apk(decoded: Path, target: Target) -> tuple[str, str]:
    manifest_path = decoded / "AndroidManifest.xml"
    if not manifest_path.is_file():
        fail(f"apktool 解码目录缺少 AndroidManifest.xml: {decoded}")
    manifest = manifest_path.read_text(encoding="utf-8")
    if f'package="{STANDARD_PACKAGE}"' not in manifest:
        fail(
            f"输入 APK 的 Manifest package 不是主线标准包 {STANDARD_PACKAGE}；"
            "请传入 standard Release APK，不要传旧支线 APK。"
        )
    old_occurrences = manifest.count(STANDARD_PACKAGE)
    if old_occurrences < 1:
        fail("AndroidManifest.xml 中没有可替换的主线包名")
    manifest = manifest.replace(STANDARD_PACKAGE, target.package)

    label_attr = f'android:label="{STANDARD_LABEL}"'
    label_occurrences = manifest.count(label_attr)
    if label_occurrences != 1:
        fail(f"AndroidManifest.xml 中 application label 出现 {label_occurrences} 次（预期 1 次），请检查 APK 是否被改动。")
    manifest = manifest.replace(label_attr, f'android:label="{target.label}"')
    if STANDARD_PACKAGE in manifest:
        fail("Manifest 替换后仍残留主线包名")
    manifest_path.write_text(manifest, encoding="utf-8")

    yml_path = decoded / "apktool.yml"
    if not yml_path.is_file():
        fail(f"apktool 解码目录缺少 apktool.yml: {decoded}")
    yml = yml_path.read_text(encoding="utf-8")
    match = re.search(r"(?m)^(  versionName:\s*)(\S.*?)\s*$", yml)
    if match is None:
        fail("apktool.yml 中找不到 versionInfo.versionName")
    base_version = match.group(2).strip()
    target_version = f"{base_version}{target.version_suffix}"
    yml = yml[: match.start()] + match.group(1) + target_version + yml[match.end() :]
    yml_path.write_text(yml, encoding="utf-8")
    return base_version, target_version


def verify_variant(
    *,
    aapt2: str,
    zipalign: str,
    apksigner: str,
    apk: Path,
    target: Target,
    expected_version_code: str,
    expected_version_name: str,
    expected_dex: dict[str, str],
    expected_cert: str,
) -> None:
    badging = parse_badging(aapt2, apk)
    if badging["package"] != target.package:
        fail(f"{apk.name}: 包名不符，实际 {badging['package']!r}，预期 {target.package!r}")
    if badging["label"] != target.label:
        fail(f"{apk.name}: 应用名不符，实际 {badging['label']!r}，预期 {target.label!r}")
    if badging["versionCode"] != expected_version_code:
        fail(f"{apk.name}: versionCode 不符，实际 {badging['versionCode']!r}，预期 {expected_version_code!r}")
    if badging["versionName"] != expected_version_name:
        fail(f"{apk.name}: versionName 不符，实际 {badging['versionName']!r}，预期 {expected_version_name!r}")

    resource_package = inspect_resource_package(aapt2, apk)
    if resource_package != target.package:
        fail(f"{apk.name}: resources.arsc 包名不符，实际 {resource_package!r}，预期 {target.package!r}")

    manifest_tree = inspect_manifest(aapt2, apk)
    if STANDARD_PACKAGE in manifest_tree:
        fail(f"{apk.name}: 编译后的 AndroidManifest.xml 仍残留主线包名 {STANDARD_PACKAGE}")
    required_strings = [
        f'package="{target.package}"',
        f"{target.package}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        f"{target.package}.preset-files",
        f"{target.package}.shizuku",
        f"{target.package}.androidx-startup",
        f"{target.package}.rear",
    ]
    for needle in required_strings:
        if needle not in manifest_tree:
            fail(f"{apk.name}: 编译后的 AndroidManifest.xml 缺少预期项: {needle}")

    actual_dex = dex_hashes(apk)
    if actual_dex != expected_dex:
        fail(f"{apk.name}: DEX 与主线标准 APK 不一致（apktool 应使用 -s 保留 DEX）")

    verify_alignment(zipalign, apk)
    actual_cert = cert_digest(apksigner, apk)
    if actual_cert != expected_cert:
        fail(
            f"{apk.name}: 签名证书与主线标准 APK 不一致（实际 {actual_cert}，预期 {expected_cert}）；"
            "请检查 release keystore 配置。"
        )


def copy_atomic(source: Path, destination: Path) -> None:
    destination.parent.mkdir(parents=True, exist_ok=True)
    temporary = destination.with_name(f".{destination.name}.tmp-{os.getpid()}")
    try:
        shutil.copy2(source, temporary)
        os.replace(temporary, destination)
    finally:
        if temporary.exists():
            temporary.unlink()


def main() -> None:
    parser = argparse.ArgumentParser(description="主线标准 APK 后处理重打包为 Apple Music / QQ 音乐伪装包")
    parser.add_argument("--apk", type=Path, default=DEFAULT_APK, help=f"主线标准 Release APK 路径（默认 {DEFAULT_APK}）")
    parser.add_argument(
        "--targets",
        default=",".join(DEFAULT_TARGETS),
        help="伪装目标，逗号分隔：vivo(别名 apple/applemusic)、qq(别名 qqmusic)；默认 vivo,qq",
    )
    parser.add_argument("--out-dir", type=Path, default=REPO_ROOT / "dist" / "stages", help="输出目录（默认 dist/stages）")
    parser.add_argument("--date", default=date.today().strftime("%Y%m%d"), help="归档文件名中的日期，默认今天 YYYYMMDD")
    parser.add_argument("--no-standard-copy", action="store_true", help="只生成伪装包，不归档/复制主线标准 APK")
    args = parser.parse_args()

    if not re.fullmatch(r"\d{8}", args.date):
        fail("--date 必须是 YYYYMMDD 格式，例如 20261228")
    input_apk = args.apk.expanduser().resolve()
    if not input_apk.is_file():
        fail(f"找不到主线标准 APK: {input_apk}；请先运行 ./gradlew :app:assembleStandardRelease")
    out_dir = args.out_dir.expanduser().resolve()
    targets = resolve_targets(args.targets)

    apktool = find_apktool()
    build_tools_dir, android_tools = find_android_tools()
    aapt2 = android_tools["aapt2"]
    zipalign = android_tools["zipalign"]
    apksigner = android_tools["apksigner"]
    signing = find_signing_config()

    input_badging = parse_badging(aapt2, input_apk)
    if input_badging["package"] != STANDARD_PACKAGE:
        fail(
            f"输入 APK 包名为 {input_badging['package']!r}，不是主线标准包 {STANDARD_PACKAGE}；"
            "请传入 standard Release APK。"
        )
    base_version = input_badging["versionName"]
    base_version_code = input_badging["versionCode"]
    if not base_version or not base_version_code:
        fail("无法从输入 APK 读取 versionName / versionCode")
    expected_dex = dex_hashes(input_apk)
    expected_cert = cert_digest(apksigner, input_apk)

    info(f"输入主线 APK: {input_apk}")
    info(f"版本: {base_version} ({base_version_code})，apktool: {' '.join(apktool)}")
    info(f"build-tools: {build_tools_dir}")
    info(f"签名: {'debug keystore 回落' if signing['is_debug'] else 'release keystore'} ({Path(str(signing['store_file'])).name})")
    info(f"签名证书 SHA-256: {expected_cert}")

    out_dir.mkdir(parents=True, exist_ok=True)
    if not args.no_standard_copy:
        standard_destination = out_dir / f"AliveSmusic-{base_version}-{args.date}.apk"
        if standard_destination.resolve() != input_apk:
            copy_atomic(input_apk, standard_destination)
            info(f"主线标准包归档: {standard_destination} (sha256 {sha256_file(standard_destination)[:16]}…)")
        else:
            info(f"主线标准包已在输出目录: {standard_destination}")

    with tempfile.TemporaryDirectory(prefix="aura-repack-") as temp_root:
        for target in targets:
            info(f"—— 重打包 {target.label} ({target.package}) ——")
            work = Path(temp_root) / target.key
            decoded = work / "decoded"
            unsigned_apk = work / "unsigned.apk"
            aligned_apk = work / "aligned.apk"
            signed_apk = work / "signed.apk"

            run(apktool + ["d", "-s", "-f", "-o", str(decoded), str(input_apk)], f"apktool 解码 ({target.label})")
            yml_base_version, target_version = patch_decoded_apk(decoded, target)
            if yml_base_version != base_version:
                fail(
                    f"apktool.yml 中的 versionName ({yml_base_version!r}) 与 APK badging ({base_version!r}) 不一致，"
                    "拒绝继续以免改错版本号。"
                )
            run(apktool + ["b", "-f", "-o", str(unsigned_apk), str(decoded)], f"apktool 重建 ({target.label})")
            run([zipalign, "-f", "-P", "16", "4", str(unsigned_apk), str(aligned_apk)], f"zipalign ({target.label})")
            run(
                [
                    apksigner,
                    "sign",
                    "--ks",
                    str(signing["store_file"]),
                    "--ks-key-alias",
                    str(signing["key_alias"]),
                    "--ks-pass",
                    f"pass:{signing['store_password']}",
                    "--key-pass",
                    f"pass:{signing['key_password']}",
                    # 主线 minSdk 33：关闭会依赖 JAR 清单的 v1 签名，明确写入 v2 + v3 签名块。
                    "--v1-signing-enabled",
                    "false",
                    "--v2-signing-enabled",
                    "true",
                    "--v3-signing-enabled",
                    "true",
                    "--v4-signing-enabled",
                    "false",
                    "--out",
                    str(signed_apk),
                    str(aligned_apk),
                ],
                f"apksigner 签名 ({target.label})",
            )
            verify_variant(
                aapt2=aapt2,
                zipalign=zipalign,
                apksigner=apksigner,
                apk=signed_apk,
                target=target,
                expected_version_code=base_version_code,
                expected_version_name=target_version,
                expected_dex=expected_dex,
                expected_cert=expected_cert,
            )
            destination = out_dir / f"AliveSmusic-{target_version}-{args.date}.apk"
            copy_atomic(signed_apk, destination)
            info(
                f"完成: {destination} | versionName={target_version} | "
                f"size={destination.stat().st_size / 1024 / 1024:.1f} MiB | sha256={sha256_file(destination)}"
            )

    info("全部完成；未改动 DEX，Manifest/资源表包名、应用名、versionName、对齐与签名均已校验。")


if __name__ == "__main__":
    main()