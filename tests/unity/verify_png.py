"""Check exported files through Pillow rather than using the application's decoder."""
import json, zipfile, sys
from pathlib import Path
from PIL import Image

ref=Path(sys.argv[1])
with Image.open("checks/alpha.png") as im:
    assert im.mode=="RGBA" and im.size==(2,2)
    assert im.tobytes()==bytes.fromhex("112233004456780191abcd80fe0abcff")
    print("PASS straight RGBA with alpha 0, 1, 128, 255")
with zipfile.ZipFile("checks/PNG-example.zip") as z:
    assert z.testzip() is None
    manifest=json.loads(z.read("textures.json"))
    assert len(manifest)==28 and len(z.namelist())==29
    assert len({item["file"] for item in manifest})==28
    for record in manifest:
        with z.open(record["file"]) as fp,Image.open(fp) as image:
            assert image.mode=="RGBA"
            assert image.size==(record["width"],record["height"])
            data=image.tobytes()
        expected=(ref/(record["texture"]+".rgba")).read_bytes()
        assert len(expected)==len(data)
        error=max(abs(x-y) for x,y in zip(data,expected))
        assert error<=(1 if record["format"].startswith("ASTC") else 0)
        print(record["file"],record["format"],"max RGBA channel error",error)
    print("PASS 28 PNGs, JSON manifest, ZIP CRC")
