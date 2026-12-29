"""Validate schemas/login-facet-v1.vectors.json against the Login facet v1 schema with python-jsonschema.

Usage: python3 schemas/test_login_facet_vectors.py   (needs the `jsonschema` package; no format checker is used)
"""
import json
from decimal import Decimal
import pathlib
import sys

from jsonschema import Draft202012Validator

here = pathlib.Path(__file__).resolve().parent
schema = json.loads((here / "login-facet-v1.schema.json").read_text(encoding="utf-8"))
vectors = json.loads((here / "login-facet-v1.vectors.json").read_text(encoding="utf-8"), parse_float=Decimal)

Draft202012Validator.check_schema(schema)
validator = Draft202012Validator(schema)

failures = [v["name"] for v in vectors if validator.is_valid(v["facet"]) != v["valid"]]
for name in failures:
    print("FAILED:", name, file=sys.stderr)
if failures:
    sys.exit(1)
print(f"python-jsonschema: {len(vectors)} vectors OK")
