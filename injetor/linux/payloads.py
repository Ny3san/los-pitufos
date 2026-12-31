"""payloads.py <pitufos.dll> <folder>: takes the <version>.bin files out of a finished DLL, so Linux gets the same mod."""
import io, pathlib, re, struct, sys, zipfile

data = pathlib.Path(sys.argv[1]).read_bytes()
out = pathlib.Path(sys.argv[2])
out.mkdir(parents=True, exist_ok=True)
versions = re.findall(r'X\("([^"]+)"', (pathlib.Path(__file__).parent.parent / "cpp/versions.h").read_text())


def u32(at):
    return struct.unpack_from(">I", data, at)[0]


def end(at):
    """The end of the payload that starts here (its layout is in pitufos.cpp), or None."""
    while size := u32(at):
        if not re.fullmatch(rb"dev/pitufos/dll/[\w$]+", data[at + 4:at + 4 + size][:200]):
            return None
        at += 4 + size
        at += 4 + u32(at)
    if data[at + 4:at + 8] != b"PK\3\4":
        return None
    stop = data.index(b"PK\5\6", at) + 22
    assert zipfile.ZipFile(io.BytesIO(data[at + 4:stop])).testzip() is None
    return stop


found = []
for match in re.finditer(rb"\0\0\0.dev/pitufos/dll/", data, re.S):
    if match.start() % 16 == 0 and (not found or match.start() >= found[-1][1]) and (stop := end(match.start())):
        found.append((match.start(), stop))
assert len(found) == len(versions), f"{len(found)} payloads for {versions}"
for version, (start, stop) in zip(versions, found):
    (out / f"{version}.bin").write_bytes(data[start:stop])
    print(version, stop - start)
