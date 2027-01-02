"""Reconcile the evaluation files and an optional independent Blind499 replay."""
import argparse
import csv
import hashlib
import unicodedata
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
HERE = ROOT / "docs/0.49.18"
PREVIOUS = ROOT / "docs/0.49.17"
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
    from datetime import datetime
    inputs, expected, scores, fresh = [load(HERE / (n + ".tsv"))
                                      for n in ("total", "expected", "scores", "independent")]
    archive = load(PREVIOUS / "total.tsv")
    prior = load(PREVIOUS / "expected.tsv")
    old_scores = load(PREVIOUS / "scores.tsv")
    fixed = {k for k, v in old_scores.items() if k.startswith("J") and v["grade"] != "OK"}
    check(len(archive) == 418 and list(prior) == list(archive), "archive")
    check(len(fixed) == 7 and len(inputs) == 466 and list(inputs) == list(expected), "coverage")
    check(all(row == inputs[k] for k,row in archive.items()), "archive changed")
    check(all(all(row[f] == "-" for f in ("reference", "tags", "invariants"))
              for row in inputs.values()), "reference leak")
    known = {normalized(r["input"]) for r in archive.values()}
    refs = load(PREVIOUS / "independent.tsv")
    previous = old_scores
    all_ids = list(archive)
    scored_ids = set(fixed)
    for folder, tag in ((HERE / "first","K"), (HERE,"L")):
        locked, collected = [datetime.fromisoformat((folder / n).read_text().strip())
                             for n in ("lock-utc.txt", "corpus-utc.txt")]
        check(locked < collected, "holdout timing")
        for line in (folder / "holdout.sha256").read_text().splitlines():
            digest, file = line.split("  ",1)
            check(hashlib.sha256((folder / Path(file).name).read_bytes()).hexdigest() == digest, file)
        new = load(folder / "independent.tsv")
        check(list(new) == [f"{tag}{i:02d}" for i in range(1, 25)], tag)
        all_ids += list(new)
        check(list(load(folder / "total.tsv")) == all_ids, "archive + holdout")
        for k, row in new.items():
            key = normalized(row["input"])
            check(key not in known and key, k)
            known.add(key)
            check(all(row[n] == archive["J"+k[1:]][n] for n in ("from", "to")), k)
        refs.update(new)
        scored_ids.update(new)
        current = load(folder / "scores.tsv")
        correct = load(folder / "expected.tsv")
        check(set(current) == scored_ids and list(correct) == all_ids, "score coverage")
        for k, row in current.items():
            check(all(row[n] == inputs[k][n] == refs[k][n] for n in ("input", "from", "to")), k)
            check(all(row[n] == refs[k][n] for n in ("reference", "invariants")), k)
            check(all(row[n] == correct[k][n] for n in ("output", "status", "engine")), k)
            check(row["reason1"] and row["reason2"], k)
            check((row["status"] == "ok") == (row["grade"] != "REFUSED"), k)
            if k not in new:
                before = old_scores[k] if k in fixed else previous[k]
                check(row["before"] == before["output"] and row["initial_grade"] == before["grade"], k)
        for group in ("JK" if tag == "K" else "JKL"):
            score(folder / "scores.tsv", group, 7 if group == "J" else 24)
        previous = current
    changed = [k for k in archive if any(prior[k][n] != expected[k][n] for n in ("output", "status"))]
    print("Changed answers on prior corpus", changed)
    check(set(changed) >= fixed, "unresolved prior failures")
    observed = {k: expected[k] for k in scores}
    check(observed == load(HERE / "evidence/replayed.tsv"), "signed APK replay")
    if args.replay:
        replay = load(args.replay)
        check(replay == observed or replay == expected, "expected matching 55 or 466 rows")
        print("Matching replay", len(replay))


if __name__ == "__main__":
    main()
