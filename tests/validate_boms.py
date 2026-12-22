"""Offline CycloneDX 1.5 validation. Supply schema/ from the official specification tag 1.5."""
import argparse
import hashlib
import json
from pathlib import Path

from jsonschema import Draft7Validator, FormatChecker
from referencing import Registry, Resource
from referencing.jsonschema import DRAFT7


def validate(folder: Path, documents):
    registry = Registry()
    base = "http://cyclonedx.org/schema/"
    for name in ("spdx.schema.json", "jsf-0.82.schema.json", "bom-1.5.schema.json"):
        raw = (folder / name).read_bytes()
        schema = json.loads(raw)
        uri = base + name
        registry = registry.with_resource(uri, Resource.from_contents(schema, default_specification=DRAFT7))
        print("Schema", name, hashlib.sha256(raw).hexdigest())
    Draft7Validator.check_schema(schema)
    validator = Draft7Validator(schema, registry=registry, format_checker=FormatChecker())
    for path in documents:
        raw = path.read_bytes()
        data = json.loads(raw)
        validator.validate(data)
        print("PASS", path.name, len(data["components"]), "components", hashlib.sha256(raw).hexdigest())


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("schema", type=Path)
    parser.add_argument("sbom", nargs="+", type=Path)
    args=parser.parse_args()
    validate(args.schema, args.sbom)
