"""testar.py <version> [ornithe|<fabric loader version>]: opens the real game, runs dist/pitufos-linux on it and checks that the mod
loaded. 1.21.11 and 26.2 also make a world and open the menu. "ornithe" is the 1.8.9 of OneClient: its libraries are in
ornithe-1.8.9.json. Needs a display (xvfb-run), xdotool and ImageMagick. Pictures and logs go to injetor/build/linux/test/<version>[-<mode>]."""
import concurrent.futures, json, os, pathlib, subprocess, sys, time, urllib.request, zipfile

root = pathlib.Path(__file__).resolve().parents[2]
version, mode = sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else None
base = root / "injetor/build/linux/test"
run, natives_dir = base / (f"{version}-{mode}" if mode else version), base / "natives" / version
run.mkdir(parents=True, exist_ok=True)
natives_dir.mkdir(parents=True, exist_ok=True)
MAVENS = ["https://libraries.minecraft.net/", "https://meta.polyfrost.org/maven/", "https://maven.legacyfabric.net/", "https://repo1.maven.org/maven2/"]


def get(url):
    for last in (False, False, True):
        try:
            return urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "linux-test"}), timeout=60).read()
        except OSError:
            if last: raise
            time.sleep(2)


def fetch(rel, path, bases):
    """Saves the file from the first base that has it; a file already here is kept. Bases are joined with rel."""
    if not path.exists():
        for one in bases:
            try:
                data = urllib.request.urlopen(one + rel, timeout=60).read()
            except OSError:
                continue
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
            break
        else:
            raise SystemExit(f"not found: {rel}")
    return path


def allowed(library):
    ok = "rules" not in library
    for rule in library.get("rules", []):
        if rule.get("os", {}).get("name", "linux") == "linux": ok = rule["action"] == "allow"
    return ok


manifest = json.loads(get("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"))
game = json.loads(get(next(v["url"] for v in manifest["versions"] if v["id"] == version)))
overridden = []
jobs, classpath, extract = [], [], []  # (rel, path, bases) to download; jars for the classpath; native jars to unpack
libs = base / "libraries"


def add(rel, bases, into=classpath):
    path = libs / rel
    jobs.append((rel, path, bases))
    into.append(path)


if mode == "ornithe":
    profile = json.loads((root / "injetor/linux/ornithe-1.8.9.json").read_text())
    main = profile["mainClass"]
    blocked = {lib["name"] for lib in game["libraries"] if not allowed(lib)}  # the Mojang rules: e.g. Twitch's natives are not for Linux
    for lib in profile["libraries"]:
        if lib["name"] in blocked: continue
        group, name, number = lib["name"].split(":")
        rel = f"{group.replace('.', '/')}/{name}/{number}/{name}-{number}" + ("-natives-linux" if "natives" in lib else "") + ".jar"
        add(rel, list(dict.fromkeys(filter(None, [lib.get("url")] + MAVENS))), extract if "natives" in lib else classpath)
elif mode:
    profile = json.loads(get(f"https://meta.fabricmc.net/v2/versions/loader/{version}/{mode}/profile/json"))
    main = profile["mainClass"]
    for lib in profile["libraries"]:
        group, name, number = lib["name"].split(":")
        overridden.append(f"{group.replace('.', '/')}/{name}/")
        add(f"{group.replace('.', '/')}/{name}/{number}/{name}-{number}.jar", [lib["url"]])
for lib in ([] if mode == "ornithe" else game["libraries"]):
    if allowed(lib) and "artifact" in lib["downloads"]:
        rel = lib["downloads"]["artifact"]["path"]
        if not any(rel.startswith(one) for one in overridden): add(rel, MAVENS)
if not mode:
    main = game["mainClass"]
jobs.append((game["downloads"]["client"]["url"], base / f"{version}.jar", [""]))
classpath.append(base / f"{version}.jar")
index = base / "assets/indexes" / (game["assetIndex"]["id"] + ".json")
fetch("", index, [game["assetIndex"]["url"]])
hashes = {o["hash"] for o in json.loads(index.read_text())["objects"].values()}
jobs += [(f"{h[:2]}/{h}", base / "assets/objects" / h[:2] / h, ["https://resources.download.minecraft.net/"]) for h in hashes]
with concurrent.futures.ThreadPoolExecutor(32) as pool:
    list(pool.map(lambda one: fetch(*one), jobs))
for jar in extract:
    with zipfile.ZipFile(jar) as z:
        for member in z.namelist():
            if member.endswith(".so"): (natives_dir / pathlib.Path(member).name).write_bytes(z.read(member))

(run / "options.txt").write_text("onboardAccessibility:false\nguiScale:2\ntutorialStep:none\nskipMultiplayerWarning:true\nnarrator:0\npauseOnLostFocus:false\nrenderDistance:4\nmaxFps:30\n")
log = run / "game.log"
java = os.path.join(os.environ["JAVA_HOME"], "bin/java")
extra = ["-Dfabric.fixPackageAccess=true", "-Dfabric.gameVersion=1.8.9", f"-Djava.library.path={natives_dir}"] if mode == "ornithe" else []
process = subprocess.Popen([java, "-Xmx3G", *extra, "-cp", ":".join(map(str, classpath)), main, "--username", "Tester", "--version", version,
                            "--gameDir", str(run), "--assetsDir", str(base / "assets"), "--assetIndex", game["assetIndex"]["id"],
                            "--accessToken", "0", "--width", "854", "--height", "480"], cwd=run, stdout=log.open("w"), stderr=subprocess.STDOUT)


def shot(name):
    subprocess.run(["import", "-window", "root", str(run / f"{name}.png")], check=False)


def do(*keys, wait=3):
    subprocess.run(["xdotool", *map(str, keys)], check=True)
    time.sleep(wait)


def until(text, seconds):
    for _ in range(seconds):
        if text in log.read_text(errors="replace"): return
        if process.poll() is not None: break
        time.sleep(1)
    shot("failed")
    raise SystemExit(f"no '{text}' in the log:\n" + log.read_text(errors="replace")[-6000:])


def inject():
    # a try that fails after its first classes are in the game must not block the next one
    broken = run / "broken"
    broken.write_bytes((root / "injetor/dist/pitufos-linux").read_bytes().replace(b"lib/dev/pitufos/weaver/Weaver.class", b"lix/dev/pitufos/weaver/Weaver.class"))
    broken.chmod(0o755)
    (run / "broken.version").write_text("local")  # no swap for the release (cpp/linux.cpp, update)
    failed = subprocess.run([broken], capture_output=True, text=True, timeout=150)
    print("broken:", failed.stderr)
    assert failed.returncode == 1 and "ClassNotFoundException: dev.pitufos.weaver.Weaver" in failed.stderr, "the broken library did not fail as planned"
    result = subprocess.run([root / "injetor/dist/pitufos-linux"], capture_output=True, text=True, timeout=150)
    print(result.stdout, result.stderr)
    assert result.returncode == 0, "the injector failed"
    again = subprocess.run([root / "injetor/dist/pitufos-linux"], capture_output=True, text=True, timeout=150)
    print("again:", again.stderr)
    assert again.returncode == 1 and "already loaded" in again.stderr, "a second injection was not refused"


try:
    if mode == "ornithe":
        time.sleep(90)  # the window opens while the game loads; the DLL waits for the game itself
        shot("1-title")
        inject()
        until("Injected: ", 5)
        time.sleep(20)
        shot("2-injected")
    else:
        until("Created: ", 180)  # the first texture atlas
        time.sleep(15)
        shot("1-title")
        inject()
        until("Injected: ", 5)
        time.sleep(20)
        shot("2-injected")
        do("mousemove", 427, 236, "click", 1)
        shot("3-create")
        do("mousemove", 268, 446, "click", 1)
        until("joined the game", 120)
        time.sleep(10)
        shot("4-world")
        do("key", "Shift_R")
        shot("5-menu")
    assert process.poll() is None, "the game closed"
    text = log.read_text(errors="replace")
    print("\n".join(line for line in text.splitlines() if "itufos" in line or "Injected" in line or "Hook without" in line or "UnsatisfiedLink" in line)[:4000])
finally:
    process.kill()
