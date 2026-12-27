"""testar.py <version> [fabric loader]: opens the real game, runs dist/pitufos-linux, makes a world and opens the menu.
Needs a display (xvfb-run), xdotool and ImageMagick. Pictures and logs go to dll/build/linux/test/<version>."""
import concurrent.futures, json, os, pathlib, subprocess, sys, time, urllib.request

root = pathlib.Path(__file__).resolve().parents[2]
version, loader = sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else None
base = root / "dll/build/linux/test"
run = base / version
run.mkdir(parents=True, exist_ok=True)


def get(url):
    for last in (False, False, True):
        try:
            return urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "linux-test"}), timeout=60).read()
        except OSError:
            if last: raise
            time.sleep(2)


def save(url, path):
    if not path.exists():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(get(url))
    return path


def allowed(library):
    ok = "rules" not in library
    for rule in library.get("rules", []):
        if rule.get("os", {}).get("name", "linux") == "linux": ok = rule["action"] == "allow"
    return ok


manifest = json.loads(get("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"))
game = json.loads(get(next(v["url"] for v in manifest["versions"] if v["id"] == version)))
files = {lib["downloads"]["artifact"]["url"]: base / "libraries" / lib["downloads"]["artifact"]["path"]
         for lib in game["libraries"] if allowed(lib) and "artifact" in lib["downloads"]}
main = game["mainClass"]
if loader:
    profile = json.loads(get(f"https://meta.fabricmc.net/v2/versions/loader/{version}/{loader}/profile/json"))
    main = profile["mainClass"]
    for lib in profile["libraries"]:
        group, name, number = lib["name"].split(":")
        path = f"{group.replace('.', '/')}/{name}/{number}/{name}-{number}.jar"
        files = {url: file for url, file in files.items() if f"/{group.replace('.', '/')}/{name}/" not in url}
        files[lib["url"] + path] = base / "libraries" / path
files[game["downloads"]["client"]["url"]] = base / f"{version}.jar"
index = save(game["assetIndex"]["url"], base / "assets/indexes" / (game["assetIndex"]["id"] + ".json"))
assets = {o["hash"] for o in json.loads(index.read_text())["objects"].values()}
wanted = list(files.items()) + [(f"https://resources.download.minecraft.net/{h[:2]}/{h}", base / "assets/objects" / h[:2] / h) for h in assets]
with concurrent.futures.ThreadPoolExecutor(32) as pool:
    list(pool.map(lambda one: save(*one), wanted))

(run / "options.txt").write_text("onboardAccessibility:false\nguiScale:2\ntutorialStep:none\nskipMultiplayerWarning:true\nnarrator:0\npauseOnLostFocus:false\nrenderDistance:4\nmaxFps:30\n")
log = run / "game.log"
java = os.path.join(os.environ["JAVA_HOME"], "bin/java")
process = subprocess.Popen([java, "-Xmx3G", "-cp", ":".join(map(str, files.values())), main, "--username", "Tester", "--version", version,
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


try:
    until("Created: ", 180)  # the first texture atlas
    time.sleep(15)
    shot("1-title")
    result = subprocess.run([root / "dist/pitufos-linux"], capture_output=True, text=True, timeout=150)
    print(result.stdout, result.stderr)
    until("Injected: ", 5)
    assert result.returncode == 0
    time.sleep(20)
    again = subprocess.run([root / "dist/pitufos-linux"], capture_output=True, text=True, timeout=150)
    print("again:", again.stderr)
    assert again.returncode == 1 and "already loaded" in again.stderr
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
