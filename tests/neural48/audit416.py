"""Reconcile the evaluation files and an optional independent Blind499 replay."""
import argparse
import csv
import hashlib
import unicodedata
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
HERE = ROOT / "docs/0.49.16"
PREVIOUS = ROOT / "docs/0.49.15"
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
    verify_hashes(HERE / ("profile-code.sha256" if profile else "locked-code.sha256"))
    verify_hashes(HERE / "holdout.sha256")
    inputs = load(HERE / "total.tsv")
    old = load(PREVIOUS / "total.tsv")
    before = load(PREVIOUS / "expected.tsv")
    expected = load(HERE / "expected.tsv")
    check(len(old) == 274 and len(inputs) == 346 and inputs.keys() == expected.keys(), "incomplete corpus")
    check(all(inputs[k] == row for k,row in old.items()), "modified prior input")
    check(all(all(row[n] == "-" for n in ("reference","tags","invariants")) for row in inputs.values()), "reference leak")
    known = {normalized(x["input"]) for x in old.values()}
    directions = [(old[k]["from"],old[k]["to"]) for k in old if k.startswith("Q")]
    for tag, name in (("R","round-r"),("S","round-s"),("F","independent")):
        examples = load(HERE / (name + ".tsv"))
        check(list(examples) == [f"{tag}{n:02}" for n in range(1,25)],tag)
        check([(x["from"],x["to"]) for x in examples.values()] == directions,tag)
        for k, row in examples.items():
            key = normalized(row["input"])
            check(key not in known and all(row[n]==inputs[k][n] for n in ("from","to","input")), k)
            known.add(key)
    changed = sorted(k for k in old if before[k]!=expected[k])
    check(changed == "Q04 Q06 Q07 Q10 Q12 Q16".split(),changed)
    print("Previous outputs changed", changed)
    scores = load(HERE / "scores.tsv")
    check(set(scores)==set(changed) | (set(inputs) - set(old)), "score IDs")
    for key, row in scores.items():
        check(all(row[field] == expected[key][field] for field in ("output","status","engine")),key)
        check(row["input"] == inputs[key]["input"],key)
    for folder,groups in (("first","QR"),("second","QRS"),("","QRSF")):
        for group in groups:
            score(HERE / folder / "scores.tsv",group,6 if group=="Q" else 24)
    if args.replay:
        actual = load(args.replay)
        check(actual == expected,sorted(k for k in set(actual)|set(expected) if actual.get(k)!=expected.get(k)))
        print("Matching replay",len(actual))


if __name__ == "__main__":
    main()
