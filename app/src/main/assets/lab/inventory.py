"""Read local Unity files with UnityPy. No downloading or export of game data.
Run: python -I inventory.py ./MyAssets inventory.json
"""
import argparse, collections, hashlib, json, pathlib, re, sys

def inventory(root):
    import UnityPy
    if not root.exists() or root.is_symlink():
        raise ValueError("Use an existing local file or folder, not a symbolic link")
    files, counts, failures = [], collections.Counter(), 0
    for p in sorted(root.rglob("*")) if root.is_dir() else [root]:
        if p.is_symlink() or not p.is_file():
            continue
        if root.is_dir() and not (p.name in ("__data","globalgamemanagers") or
          p.suffix.lower() in {".assets",".bundle",".unity3d",".unityfs",".assetbundle",".ab"} or
          re.fullmatch(r"(CAB-)?[a-f0-9]{32,64}",p.name,re.I)):
            continue
        entry={"file":p.relative_to(root).as_posix() if p!=root else p.name,"objects":[]}
        files.append(entry)
        try:
            entry["bytes"]=p.stat().st_size
            with p.open("rb") as f:
                digest=hashlib.sha256()
                for block in iter(lambda:f.read(1048576),b""):
                    digest.update(block)
                entry["sha256"]=digest.hexdigest()
            env=UnityPy.load(str(p))
            if not env.objects:
                raise ValueError("No parsed objects")
            for obj in env.objects:
                kind=obj.type.name
                item={"kind":kind,"id":str(obj.path_id),"bytes":obj.byte_size,
                      "node":str(obj.assets_file.name),"unity":str(obj.assets_file.unity_version)}
                try:
                    name=obj.peek_name()
                    if name:item["name"]=str(name)
                except Exception as ex:
                    item["name_error"]=type(ex).__name__
                counts[kind]+=1
                entry["objects"].append(item)
        except Exception as ex:
            entry["error"]=type(ex).__name__+" "+str(ex)[:180];failures+=1
    return dict(schema="atlas.inventory.1",files=files,types=dict(sorted(counts.items())),failures=failures)

if __name__=="__main__":
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument("input",type=pathlib.Path)
    cli.add_argument("report",type=pathlib.Path)
    args=cli.parse_args()
    result=inventory(args.input)
    with args.report.open("x",encoding="utf8") as out:json.dump(result,out,ensure_ascii=False,indent=2)
    print(len(result["files"]),"files",result["types"],result["failures"],"failures")
    sys.exit(2 if result["failures"] or not result["files"] else 0)
