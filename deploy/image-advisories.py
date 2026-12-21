"""Scan installed Alpine source package versions from local Docker saves via OSV."""
import json
import pathlib
import subprocess
import tarfile

for name in ("app", "proxy"):
    base = pathlib.Path("backend/target")
    packages = {}
    with tarfile.open(base / (name + ".tar")) as image:
        manifest = json.load(image.extractfile("manifest.json"))[0]
        for layer in manifest["Layers"]:
            with tarfile.open(fileobj=image.extractfile(layer), mode="r|*") as entries:
                for member in entries:
                    if member.name.lstrip("./") != "lib/apk/db/installed":
                        continue
                    packages.clear()
                    for entry in entries.extractfile(member).read().decode().split("\n\n"):
                        fields = dict(line.split(":", 1) for line in entry.splitlines() if ":" in line)
                        if "P" in fields:
                            packages[fields.get("o", fields["P"])] = fields["V"]
    if not packages:
        raise ValueError("Missing Alpine inventory")
    queries = [{"package": {"ecosystem": "Alpine:v3.24", "name": k}, "version": v}
               for k, v in sorted(packages.items())]
    target = base / (name + "-osv-input.json")
    target.write_text(json.dumps({"queries": queries}))
    print(name, len(queries), flush=True)
    response = subprocess.check_output(["curl", "-fsS", "--retry", "1", "--max-time", "45",
        "-H", "Content-Type: application/json", "--data-binary", "@"+str(target),
        "https://api.osv.dev/v1/querybatch"])
    (base / (name + "-osv-result.json")).write_bytes(response)
    rows = json.loads(response)["results"]
    if len(rows) != len(queries):
        raise ValueError("Incomplete response")
    for query, row in zip(queries, rows):
        if row.get("vulns"):
            print(query["package"]["name"], query["version"], [x["id"] for x in row["vulns"]])
