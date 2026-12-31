#!/usr/bin/env python3
"""Tries pitufos-linux in Minecraft 1.8.9 Rust: testar_rust.py <mc-client> <pitufos-linux>. The game draws its test world at
midnight; Fullbright has to light it and a second run has to bring the night back. Needs sudo, xvfb-run and ImageMagick."""
import os, pathlib, subprocess, sys, time

client, injector = (pathlib.Path(p).resolve() for p in sys.argv[1:3])
out = pathlib.Path("injetor/build/test-rust").resolve()
out.mkdir(parents=True, exist_ok=True)
game = subprocess.Popen([client, "--test-world", "--offline"], cwd=out, stdout=open(out / "game.log", "w"), stderr=subprocess.STDOUT,
                        env=os.environ | {"MINE_RS_FORA_DA_TELA": "1", "MINE_RS_CEU": "18000", "MINE_RS_PRINT_DIR": str(out)})


def picture(name, wait=60):
    """The mean brightness of what the game draws now."""
    file = out / f"{name}.png"
    (out / "pedido").write_text(name)
    for _ in range(wait * 4):
        time.sleep(0.25)
        if game.poll() is not None: raise SystemExit(f"the game closed: {game.returncode}\n" + (out / "game.log").read_text()[-3000:])
        if file.exists():
            time.sleep(1)  # the file is still being written
            return float(subprocess.check_output(["convert", file, "-colorspace", "Gray", "-format", "%[fx:mean]", "info:"]))
    raise SystemExit(f"no picture {name}\n" + (out / "game.log").read_text()[-3000:])


def inject(*command, ok=True, says=""):
    done = subprocess.run([str(c) for c in command], capture_output=True, text=True, timeout=60)
    print(done.stdout + done.stderr, end="", flush=True)
    assert (done.returncode == 0) == ok and says in done.stdout + done.stderr, f"expected {says!r}"
    time.sleep(1)


try:
    picture("0-start", 600)  # the first start downloads the files of the game
    time.sleep(3)
    night = picture("1-night")
    inject(injector, os.getpid(), ok=False, says="neither Minecraft")
    if pathlib.Path("/proc/sys/kernel/yama/ptrace_scope").read_text().strip() == "1": inject(injector, game.pid, ok=False, says="sudo")
    inject("sudo", injector, game.pid, says="Fullbright on")
    light = picture("2-fullbright")
    inject("sudo", injector, says="Fullbright off")  # finds the game by itself
    back = picture("3-night-again")
    for i in range(40): inject("sudo", injector, game.pid, says="Fullbright")  # with the game drawing all the time
    end = picture("4-after-40")
    print(f"night {night:.3f}  fullbright {light:.3f}  off {back:.3f}  after 40 more {end:.3f}")
    assert light > night * 1.5 and abs(back - night) < 0.01 and abs(end - night) < 0.01, "the light did not follow the module"
finally:
    game.kill()
