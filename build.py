"""Build the Android package using the Android SDK tools and JDK 17."""
from pathlib import Path
import hashlib, os, re, secrets, shutil, subprocess, sys, tempfile, zipfile

ROOT = Path(__file__).resolve().parent
os.chdir(ROOT)
SDK = Path(os.environ.get("ANDROID_HOME", r"C:\Program Files (x86)\Android\android-sdk"))
JDK = Path(os.environ.get("JAVA_HOME", r"C:\Program Files (x86)\Android\openjdk\jdk-17.0.8.101-hotspot")) / "bin"
BT = SDK / "build-tools/34.0.0"
PLATFORM = SDK / "platforms/android-34/android.jar"
DIST, BUILD = ROOT / "dist", ROOT / "build"
VERSION = "0.10.1"
VERSION_CODE = 14
APK = DIST / f"Install-Knowledge-the-APP-Android-{VERSION}.apk"
UI = ROOT / "android/ui"
MEDIA = re.compile(r"[A-Za-z0-9][A-Za-z0-9_-]*(?:\.[A-Za-z0-9_-]+)*\.(?:png|webp|jpe?g|svg|woff2|ttf)")

def asset_sources():
    # Keep scripts explicit. MainActivity.assetMime accepts media from the UI root only.
    names = {"app.js", "style.css", "index.html", "i18n.js", "design.js",
             "brand.png", "Inter.ttf", "OFL-Inter.txt"}
    names.update(p.name for p in UI.iterdir() if MEDIA.fullmatch(p.name))
    sources = {}
    for name in sorted(names):
        source = UI / name
        if len(name) > 128 or not source.is_file() or source.is_symlink():
            raise SystemExit("Missing or invalid UI asset: " + name)
        sources[name] = source
    sources["feed.json"] = ROOT / "content/feed.json"
    sources["THIRD_PARTY_NOTICES.txt"] = ROOT / "android/tools/THIRD_PARTY_NOTICES.txt"
    return sources

def verify_assets(apk, sources):
    with zipfile.ZipFile(apk) as z:
        if z.testzip() is not None:
            raise SystemExit("Corrupt APK")
        actual = sorted(n for n in z.namelist() if n.startswith("assets/"))
        if actual != sorted("assets/" + name for name in sources):
            raise SystemExit("Unexpected APK assets")
        for name, source in sources.items():
            if z.read("assets/" + name) != source.read_bytes():
                raise SystemExit("APK asset mismatch: " + name)
        if any(n.lower().endswith((".p12",".keystore",".jks",".jar",".env")) for n in z.namelist()):
            raise SystemExit("Unexpected private or build file in APK")

def run(*cmd):
    subprocess.run([str(x) for x in cmd], check=True)

def compile_dex(tmp):
    libs = sorted(Path("android/lib").glob("*.jar"))
    if len(libs) != 4:
        raise SystemExit("Run android/tools/deps.ps1 first.")
    deps = (ROOT / 'android/tools/deps.ps1').read_text(encoding="utf-8")
    for jar in libs:
        sha = hashlib.sha256(jar.read_bytes()).hexdigest().upper()
        if not re.search("/"+re.escape(jar.name)+r"', '"+sha+"'", deps):
            raise SystemExit("Unverified dependency: " + jar.name)
    classes, dex = tmp / "classes", tmp / "dex"
    classes.mkdir()
    dex.mkdir()
    run(JDK/"javac", "-encoding","UTF-8","--release","8",
        "-classpath",os.pathsep.join(map(str,[PLATFORM,*libs])),"-d",classes,*sorted(Path("android/src").rglob("*.java")))
    run(JDK/"jar","cf",tmp/"app.jar","-C",classes,".")
    d8 = Path("android/tools/r8-9.6.3.jar")
    if hashlib.sha256(d8.read_bytes()).hexdigest().upper() != "1B6A1AE2E088C7821256C71E1E5DF7B0D0B1E4ED397BEDE779BFE116754895AC":
        raise SystemExit("Unverified D8 compiler")
    run(JDK/"java","-Xmx2500m","-cp",d8,"com.android.tools.r8.D8","--release","--min-api","26",
        "--lib",PLATFORM,"--output",dex,tmp/"app.jar",*libs)
    return dex

def sign(tmp, sources):
    private = ROOT / "local/signing"
    private.mkdir(parents=True,exist_ok=True)
    key, pw = private/"rozlet.p12", private/"password.txt"
    if not key.exists():
        if pw.exists() or APK.exists() or "--init-signing" not in sys.argv:
            raise SystemExit("Missing key. Restore the original key for updates. First build only: --init-signing")
        with pw.open("x", encoding="ascii") as f:
            f.write(secrets.token_urlsafe(36))
        run(JDK/"keytool","-genkeypair","-keystore",key,"-storetype","PKCS12","-alias","rozlet",
            "-keyalg","RSA","-keysize","3072","-validity","10950","-dname","CN=Install Knowledge the APP",
            "-storepass:file",pw,"-keypass:file",pw)
    if not pw.exists(): raise SystemExit("Signing password missing.")
    signer = (JDK/"java","-jar",BT/"lib/apksigner.jar")
    run(*signer,"sign","--ks",key,"--ks-key-alias","rozlet","--ks-pass","file:"+str(pw),
        "--v4-signing-enabled","false","--out",tmp/"signed.apk",tmp/"aligned.apk")
    run(*signer,"verify","--verbose","--print-certs",tmp/"signed.apk")
    run(BT/"zipalign","-c","4",tmp/"signed.apk")
    info = subprocess.check_output([str(BT/"aapt"),"dump","badging",str(tmp/"signed.apk")]).decode("utf-8")
    for expected in ["name='cz.jirkas.installknowledge'", "versionName='"+VERSION+"'",f"versionCode='{VERSION_CODE}'","sdkVersion:'26'","launchable-activity: name='cz.jirkas.installknowledge.MainActivity'"]:
        if expected not in info: raise SystemExit("Manifest mismatch: "+expected)
    print(info.splitlines()[0])
    verify_assets(tmp/"signed.apk",sources)
    DIST.mkdir(exist_ok=True)
    os.replace(tmp/"signed.apk",APK)
    sha=hashlib.sha256(APK.read_bytes()).hexdigest()
    (DIST/"SHA256SUMS.txt").write_text(f"{sha}  {APK.name}\n",encoding="ascii")
    print(APK.name, APK.stat().st_size, sha)

def build(tmp):
    dex=compile_dex(tmp)
    if "--compile-only" in sys.argv:
        print("DEX OK", [p.name for p in dex.glob("*.dex")])
        return
    assets = tmp / "assets"
    assets.mkdir()
    sources=asset_sources()
    for name, source in sources.items():
        shutil.copyfile(source, assets/name)
    run(sys.executable, "content/validate.py", assets/"feed.json")
    run(BT/"aapt2","compile","--dir","android/res","-o",tmp/"res.zip")
    run(BT/"aapt2","link","-o",tmp/"base.apk","-I",PLATFORM,"--manifest","android/AndroidManifest.xml",
        "-A",assets,"--min-sdk-version","26","--target-sdk-version","34",tmp/"res.zip")
    with zipfile.ZipFile(tmp/"base.apk","a",compression=zipfile.ZIP_DEFLATED) as z:
        for path in dex.glob("classes*.dex"): z.write(path,path.name)
    run(BT/"zipalign","-f","4",tmp/"base.apk",tmp/"aligned.apk")
    sign(tmp,sources)

if __name__=="__main__":
    BUILD.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=BUILD) as d: build(Path(d))
