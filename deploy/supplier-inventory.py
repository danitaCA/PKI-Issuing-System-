"""Check public supplier SBOM coordinates against OSV. Keep reports in ignored target."""
import json
import subprocess
import argparse
from pathlib import Path
from urllib.parse import unquote

base = Path("backend/target")
ecosystems = {"golang": "Go", "pypi": "PyPI", "npm": "npm", "apk": "Alpine:v3.23"}
parser = argparse.ArgumentParser()
parser.add_argument("--grafana91", action="store_true", help="Review the pinned 12.4.18 Alpine 3.24 image")
candidate = parser.parse_args().grafana91
if candidate:
    ecosystems["apk"] = "Alpine:v3.24"
for image in (("grafana",) if candidate else ("mysql", "prometheus", "grafana")):
    components = json.loads((base / (image + ("91.json" if candidate else "-9.json"))).read_bytes())["components"]
    keys = set()
    for component in components:
        purl = component.get("purl", "").split("?")[0]
        kind, _, path = purl.removeprefix("pkg:").partition("/")
        name, _, version = path.rpartition("@")
        if kind not in ecosystems or not version or not name:
            continue
        if kind == "apk":
            if image != "grafana":
                raise ValueError("Verify Alpine branch before querying")
            name = name.split("/")[-1]
        keys.add((ecosystems[kind], unquote(name), unquote(version)))
    queries = [{"package": {"ecosystem": e, "name": n}, "version": v} for e,n,v in sorted(keys)]
    results = []
    for i in range(0, len(queries), 100):
        chunk = queries[i:i+100]
        raw = subprocess.check_output(["curl", "-fsS", "--retry", "2", "--max-time", "60",
            "-H", "Content-Type: application/json", "--data-binary", "@-",
            "https://api.osv.dev/v1/querybatch"], input=json.dumps({"queries": chunk}).encode())
        rows = json.loads(raw)["results"]
        if len(rows) != len(chunk):
            raise ValueError("Incomplete batch")
        results.extend(rows)
    (base / (image + ("-osv91.json" if candidate else "-osv9.json"))).write_text(json.dumps({"queries": queries, "results": results}))
    ids = {item["id"] for row in results for item in row.get("vulns", [])}
    print(image, len(keys), sum(bool(row.get("vulns")) for row in results), len(ids),
          "pagination", sum(bool(row.get("next_page_token")) for row in results), flush=True)
