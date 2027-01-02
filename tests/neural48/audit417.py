"""Reconcile the evaluation files and an optional independent Blind499 replay."""
import argparse
import csv
import hashlib
import unicodedata
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
HERE = ROOT / "docs/0.49.17"
PREVIOUS = ROOT / "docs/0.49.16"
GRADES = ("OK", "PARTIAL", "ERROR", "REFUSED")


def check(ok, context):
    if not ok:
        raise ValueError(context)


def load(path):
    data = {}
    with path.open(encoding="utf-8", newline="") as handle:
        for row in csv.DictReader(handle, delimiter="\t", quoting=csv.QUOTE_NONE):
            key = row["id"]
            check(key not in data and None not in row and None not in row.values(), (path, key))
            data[key] = row
    return data


def normalized(text):
    return "".join(c for c in unicodedata.normalize("NFKC", text).casefold() if c.isalnum()).replace("ё","е")


def verify_hashes(path):
    for line in path.read_text().splitlines():
        want, name = line.split("  ", 1)
        check(hashlib.sha256((ROOT / name).read_bytes()).hexdigest() == want, name)


def score(path, group, size):
    data = load(path)
    counts = Counter()
    for key, row in data.items():
        if not key.startswith(group):
            continue
        grade = max((row["grade1"],row["grade2"]),key=GRADES.index)
        check(grade == row["grade"], key)
        check(row["output"].strip() or grade == "REFUSED",key)
        counts[grade] += 1
    check(sum(counts.values()) == size, (path,group))
    print(path.relative_to(HERE), group, {g: counts[g] for g in GRADES}, f"{counts['OK']}/{size}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("replay", nargs="?", type=Path, help="Output of run_blind499.sh on total.tsv")
    args = parser.parse_args()
    profile = "ru.atlas.one.review411" in (ROOT / "app/build.gradle").read_text()
    verify_hashes(HERE / ("profile-code.sha256" if profile else "release-code.sha256"))
    verify_hashes(HERE / "holdout.sha256")
    # A regression found in the old archive after the final blind run
    # disabled an optional retry for Russian adjectives. Bind that delta
    # to the frozen translator and verify a replay of all 79 graded cases.
    def digest_map(name):
        return {path: sha for sha,path in (line.split("  ",1) for line in
                (HERE / name).read_text().splitlines())}
    lock = digest_map("locked-code.sha256")
    release = digest_map("release-code.sha256")
    change = "app/src/main/java/ru/fraza/translate/Details411.java"
    check(set(lock) == set(release) and {k for k in lock if lock[k]!=release[k]} == {change}, "release delta")
    check(hashlib.sha256((ROOT / change).read_bytes()).hexdigest()==release[change], "details guard")
    original = HERE / "evidence/Details411.java.txt"
    check(hashlib.sha256(original.read_bytes()).hexdigest()==lock[change], "pre-release guard")
    check(load(HERE / "evidence/blind.tsv") == load(HERE / "evidence/replayed.tsv"),
          "signed model outputs differ from the scored outputs")
    from datetime import datetime
    archive = load(PREVIOUS / "total.tsv")
    prior = load(PREVIOUS / "expected.tsv")
    check(len(archive) == 346, "prior corpus")
    inputs = load(HERE / "total.tsv")
    expected = load(HERE / "expected.tsv")
    check(len(inputs) == 418 and list(expected) == list(inputs), "unexpected corpus")
    check(all(inputs[k] == row for k, row in archive.items()), "modified prior input")
    check(all(all(row[n] == "-" for n in ("reference","tags","invariants"))
              for row in inputs.values()), "reference leak")
    known = {normalized(x["input"]) for x in archive.values()}
    directions = [(row["from"],row["to"]) for k,row in archive.items() if k.startswith("F")]
    for tag, name, stage in (("G","round-g","first"),("H","round-h","second"),("J","independent","")):
        folder = HERE / stage
        locked = datetime.fromisoformat((folder / "lock-utc.txt").read_text().strip())
        assigned = datetime.fromisoformat((folder / "corpus-utc.txt").read_text().strip())
        check(locked < assigned, tag)
        for line in (folder / "holdout.sha256").read_text().splitlines():
            want, path = line.split("  ", 1)
            check(hashlib.sha256((folder / Path(path).name).read_bytes()).hexdigest() == want, path)
        examples = load(HERE / (name + ".tsv"))
        check(examples == load(folder / "independent.tsv"), stage)
        check(list(examples) == [f"{tag}{i:02}" for i in range(1,25)],tag)
        check([(x["from"],x["to"]) for x in examples.values()] == directions, tag)
        for k, row in examples.items():
            key = normalized(row["input"])
            check(key not in known and all(row[n] == inputs[k][n] for n in ("from","to","input")), k)
            known.add(key)
        check(list(load(folder / "total.tsv")) == list(inputs)[:346+24*("GHJ".index(tag)+1)], tag)
    changed = [k for k in prior if (prior[k]["output"], prior[k]["status"]) !=
                                  (expected[k]["output"], expected[k]["status"])]
    check(sorted(changed) == "F02 F04 F05 F06 F09 F10 F12".split(), changed)
    print("Changed answers on prior corpus", changed)
    for stage, tags in (("first","FG"),("second","FGH"),("","FGHJ")):
        scores = load(HERE / stage / "scores.tsv")
        ids = set(changed) | {k for k in inputs if k[:1] in tags[1:] and k not in prior}
        check(set(scores) == ids, "missing or duplicated scores")
        for k, row in scores.items():
            check(row["input"] == inputs[k]["input"], k)
            if not stage:
                check(all(row[f] == expected[k][f] for f in ("output","status","engine")),k)
            check(row["reason1"] and row["reason2"], k)
        for tag in tags:
            score(HERE / stage / "scores.tsv", tag, 7 if tag == "F" else 24)
    check(load(HERE / "evidence/replayed.tsv") == {k:expected[k] for k in ids}, "detached evidence")
    if args.replay:
        replay = load(args.replay)
        check(set(replay) in (set(expected),ids), "expected 418 or 79 rows")
        check(all(expected[k] == row for k, row in replay.items()), "output mismatch")
        print("Matching replay", len(replay))


if __name__ == "__main__":
    main()
