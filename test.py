"""Run JVM rule & UI-selector regression tests."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess

ROOT = Path(__file__).resolve().parent
IS_WINDOWS = os.name == "nt"


def exe(name: str) -> str:
    return name + ".exe" if IS_WINDOWS else name


def find_jdk_bin() -> Path:
    env_home = os.environ.get("JAVA_HOME", "")
    if env_home and (Path(env_home) / "bin" / exe("javac")).exists():
        return Path(env_home) / "bin"
    default_jdk = Path("C:/Program Files/Java/jdk-21")
    if (default_jdk / "bin/javac.exe").exists():
        return default_jdk / "bin"
    javac = shutil.which("javac")
    if javac:
        return Path(javac).parent
    raise RuntimeError("JDK not found.")


def find_sdk():
    for var in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        value = os.environ.get(var, "")
        if value and Path(value).is_dir():
            return Path(value)
    return None


def platform_jar(tools: Path, sdk_arg) -> Path:
    sdk = Path(sdk_arg).resolve() if sdk_arg else find_sdk()
    if sdk is not None:
        candidates = [p for p in (sdk / "platforms").glob("android-*/android.jar")]
        if candidates:
            preferred = [p for p in candidates if p.parent.name == "android-35"]
            return (sorted(preferred or candidates))[-1]
    return tools / "platform-35_r02/android-35/android.jar"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--tools", type=Path, default=ROOT / ".android-tools")
    parser.add_argument("--build", type=Path, default=ROOT / "build")
    parser.add_argument("--sdk", type=Path, default=None, help="Android SDK root; defaults to ANDROID_HOME")
    args = parser.parse_args()

    tools = args.tools.resolve()
    build = args.build.resolve()
    out = build / "ui-tests"
    flow = build / "flow-tests"
    for directory in (out, flow):
        if directory.resolve() != directory:
            raise RuntimeError("Unexpected test output path: " + str(directory))
        if directory.exists():
            shutil.rmtree(directory)
        directory.mkdir(parents=True)
    android = platform_jar(tools, args.sdk)
    jdk_bin = find_jdk_bin()
    javac = jdk_bin / exe("javac")
    java = jdk_bin / exe("java")

    sources = (
        list((ROOT / "app/src/main/java").rglob("*.java"))
        + list((build / "gen").rglob("*.java"))
        + [p for p in (ROOT / "tests").rglob("*.java")
           if p.relative_to(ROOT / "tests").parts[0] != "runtime" and p.name != "EngineFlowTest.java"]
    )
    cmd = [str(javac), "-encoding", "UTF-8", "--release", "8", "-classpath", str(android), "-d", str(out)] + [str(p) for p in sources]
    with (build / "ui-test-compile.log").open("w", encoding="utf-8") as log:
        res = subprocess.run(cmd, stdout=log, stderr=log)
    if res.returncode:
        raise RuntimeError("Compilation failed; see " + str(build / "ui-test-compile.log"))
    # Compile device-free flow tests separately so the Android API surface of the app
    # is still checked against android.jar. Only the replay JVM sees these tiny stubs.
    cp = str(out) + os.pathsep + str(android)
    replay = [ROOT / "tests/EngineFlowTest.java"] + list((ROOT / "tests/runtime").rglob("*.java"))
    subprocess.run([str(javac), "-encoding", "UTF-8", "--release", "8", "-classpath", cp,
                    "-d", str(flow)] + [str(p) for p in replay], check=True)
    subprocess.run([str(java), "-cp", str(flow) + os.pathsep + cp,
                    "local.yuanbao.helper.EngineFlowTest"], check=True)
    for main_cls in ["RulesTest", "local.yuanbao.helper.TargetsTest", "local.yuanbao.helper.UiTest", "local.yuanbao.helper.UpdateCacheTest", "local.yuanbao.helper.UpdateTransferTest"]:
        subprocess.run([str(java), "-cp", str(out) + os.pathsep + str(android), main_cls], check=True)


if __name__ == "__main__":
    main()
