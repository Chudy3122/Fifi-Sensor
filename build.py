"""Testy + podglad + APK + EPK.   .venv\\Scripts\\python build.py [--preview]"""
import glob
import os
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent
os.chdir(ROOT)
unity = sorted(glob.glob(r"C:\Program Files\Unity\Hub\Editor\*\Editor\Data\PlaybackEngines\AndroidPlayer"))
AP = Path(unity[-1]) if unity else None
JDK = Path(os.environ.get("FIFI_JDK") or (AP / "OpenJDK" if AP else sys.exit("Brak JDK: ustaw FIFI_JDK")))
SDK = Path(os.environ.get("FIFI_SDK") or (AP / "SDK" if AP else sys.exit("Brak SDK: ustaw FIFI_SDK")))
BT = sorted((SDK / "build-tools").iterdir(), key=lambda p: [int(x) for x in re.findall(r"\d+", p.name)])[-1]
JAR = SDK / "platforms" / "android-34" / "android.jar"
JAVA, JAVAC = JDK / "bin/java.exe", JDK / "bin/javac.exe"
B = ROOT / "build"


def run(*cmd, **kw):
    r = subprocess.run([str(c) for c in cmd], capture_output=True, text=True,
                       encoding="utf-8", errors="replace", **kw)
    if r.returncode:
        sys.exit(f"BLAD: {cmd[0]}\n{r.stdout}\n{r.stderr}")
    return r.stdout + r.stderr


S = "src/pl/fifisensor/dash/"
shutil.rmtree(B, ignore_errors=True)
for d in ("pc", "classes", "dex"):
    (B / d).mkdir(parents=True, exist_ok=True)

print("[1] testy i podglad")
run(JAVAC, "-encoding", "UTF-8", "-d", "build/pc", *glob.glob("preview/**/*.java", recursive=True),
    "test/VehicleDataTest.java", "test/PerfTest.java", "test/TripTest.java", *[S + n + ".java" for n in ("Config", "Frame", "VehicleData", "Perf", "PerfView", "Renderer", "Settings", "Ui", "Trip", "Gears")])
for c in ("VehicleDataTest", "PerfTest", "TripTest"):
    print("   ", run(JAVA, "-cp", "build/pc", "pl.fifisensor.dash." + c).strip())
run(JAVA, "-Djava.awt.headless=true", "-cp", "build/pc", "pl.fifisensor.dash.Preview")
print("   ", run(JAVA, "-Djava.awt.headless=true", "-cp", "build/pc", "pl.fifisensor.dash.Simulator", "test").strip())
if "--preview" in sys.argv:
    sys.exit()

print("[2] kompilacja")
run(JAVAC, "-encoding", "UTF-8", "--release", "8", "-Xlint:-options", "-g", "-classpath", JAR,
    "-d", "build/classes", *glob.glob(S + "*.java"))
run(JAVA, "-cp", BT / "lib/d8.jar", "com.android.tools.r8.D8", "--min-api", "10", "--lib", JAR,
    "--output", "build/dex", *glob.glob("build/classes/**/*.class", recursive=True))

print("[3] APK")
m = Path("AndroidManifest.xml").read_text("utf-8")
# App Garage ukrywa wersje <= zainstalowanej, wiec numer = czas
(B / "AndroidManifest.xml").write_text(
    re.sub(r'versionCode="\d+"', f'versionCode="{int(time.time())}"', m), "utf-8")
# tylko pliki uzywane przez aplikacje, bez duzych oryginalow grafik
shutil.copytree("assets/fonts", B / "assets/fonts")
for n in ("gear.png", "logo.png", "emblem.png"):
    shutil.copy("assets/app/" + n, B / "assets" / n)
run(BT / "aapt.exe", "package", "-f", "-M", "build/AndroidManifest.xml", "-S", "res", "-A", "build/assets",
    "-I", JAR, "-F", "build/u.apk")
run(BT / "aapt.exe", "add", "../u.apk", "classes.dex", cwd=B / "dex")
run(BT / "zipalign.exe", "-f", "-p", "4", "build/u.apk", "build/a.apk")
ks = ROOT / "signing/fifisensor.jks"
if not ks.exists():
    ks.parent.mkdir(exist_ok=True)
    run(JDK / "bin/keytool.exe", "-genkeypair", "-noprompt", "-keystore", ks, "-alias", "fifi",
        "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000", "-storepass", "fifisensor",
        "-keypass", "fifisensor", "-dname", "CN=FifiSensor")
SIGN = (JAVA, "-jar", BT / "lib/apksigner.jar")
run(*SIGN, "sign", "--ks", ks, "--ks-pass", "pass:fifisensor", "--min-sdk-version", "10",
    "--v1-signing-enabled", "true", "--v2-signing-enabled", "true", "--out", "build/fifisensor.apk", "build/a.apk")
print(run(*SIGN, "verify", "--verbose", "--min-sdk-version", "10", "build/fifisensor.apk").strip())

print("[4] EPK")
sys.path.insert(0, str(ROOT / "tools"))
import epk  # noqa: E402

dk = epk.build("build/fifisensor.apk", "build/fifisensor.epk", "keys/obu_cert.pem")
epk.verify("build/fifisensor.epk", "build/fifisensor.apk", dk)
print(re.findall(r"^(?:package|sdkVersion|launchable).*",
                 run(BT / "aapt.exe", "dump", "badging", "build/fifisensor.apk"), re.M))
print("GOTOWE: build\\fifisensor.epk", (B / "fifisensor.epk").stat().st_size, "B")
