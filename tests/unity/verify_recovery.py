"""Independent readback of the Atlas demonstration export (no APK or C# execution)."""
from hashlib import sha256
from pathlib import Path
from zipfile import ZipFile

with ZipFile("Atlas-CSharp-Demo.zip") as sample, ZipFile("Atlas-CSharp-Result.zip") as z:
    assert z.testzip() is None and sample.testzip() is None
    assert len(sample.namelist()) == 8
    assert len(z.namelist()) == len(set(z.namelist())) == 10
    report = z.read("README.txt").decode("utf-8")
    original = sample.read("Original/Beacon.cs")
    assert original == Path("tests/unity/Beacon.cs").read_bytes()
    saved = {}
    for path in z.namelist():
        if path == "README.txt":
            continue
        assert not path.startswith("/") and ".." not in path and "\\" not in path
        content = z.read(path)
        digest = sha256(content).hexdigest()
        assert path + "   SHA-256 " + digest in report
        category, number, filename = path.split("/")
        assert number.isdecimal()
        saved.setdefault(category, []).append(filename)
        if category == "embedded":
            assert content == original
        elif category == "files":
            assert content == (original if filename == "Beacon.cs" else sample.read("RangeMath.cs"))
        elif category == "decompiled":
            expected = "RangeMath" if filename.startswith("RangeMath.") else "Beacon"
            assert content == Path("checks", expected + ".decompiled.cs").read_bytes()
        elif category == "il2cpp":
            assert filename.endswith(".structure.cs.txt") and b"return " not in content
            if filename.startswith("Assembly-CSharp"):
                assert content == Path("checks/Assembly-CSharp.structure.cs.txt").read_bytes()
        else:
            raise AssertionError(path)
    assert {k:len(v) for k,v in saved.items()} == {"embedded":2,"files":2,"decompiled":3,"il2cpp":2}
    print("PASS 8 inputs, 10 ZIP entries, 9 SHA-256 values, exact source copies, declarations and per-DLL exports")
