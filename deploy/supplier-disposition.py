"""Join Phase 9 OSV coordinates and the CISA catalog. No source or secrets exported."""
import collections
import csv
import json
from pathlib import Path

base = Path("backend/target")
images = {
    "mysql": ("8.0.36","a532724022429812ec797c285c1b540a644c15e248579c6bfdf12a8fbaab4964","private data network"),
    "prometheus": ("v3.5.0","63805ebb8d2b3920190daf1cb14a60871b16fd38bed42b857a3182bc621f4996","internal scrape and dashboards"),
    "grafana": ("12.3.1","2175aaa91c96733d86d31cf270d5310b278654b03f5718c59de12a865380a31f","loopback dashboard"),
}

def read(path):
    return json.loads(path.read_bytes())

catalog = read(base/"kev91.json")
kev = {x["cveID"] for x in catalog["vulnerabilities"]}
rows = []
images["grafana91"] = ("12.4.18","89a5cff883122647a8e6bedd628d747264cc657c0bdedc04e9e281388bff8dcc","loopback dashboard")
for name,(version,digest,network) in images.items():
    if name == "grafana91":
        inventory = read(base/"grafana-osv91.json")
        name = "grafana"
    else:
        inventory = read(base/(name+"-osv9.json"))
    if any(r.get("next_page_token") for r in inventory["results"]):
        raise ValueError("Incomplete advisory inventory")
    assert len(inventory["queries"]) == len(inventory["results"])
    for q,r in zip(inventory["queries"],inventory["results"]):
        for item in r.get("vulns",[]):
            key = item["id"]
            record = read(base/"records91"/(key+".json"))
            assert record["id"] == key
            aliases = set(record.get("aliases", [])) | {key}
            matches = sorted(kev & aliases)
            severity = record.get("database_specific",{}).get("severity","Unrated")
            fixes = sorted({event["fixed"] for a in record.get("affected",[])
                if all(a["package"].get(k)==v for k,v in q["package"].items())
                for span in a.get("ranges",[]) for event in span["events"] if "fixed" in event})
            rows.append([name,version,digest,network,q["package"]["ecosystem"],q["package"]["name"],
                q["version"],key,severity,",".join(matches) or "No direct alias match",
                ",".join(fixes) or "Not listed","Unverified","Open - require vendor review",
                "https://osv.dev/vulnerability/"+key])
rows.sort(key=lambda r:(not r[9].startswith("CVE-"),r[8] not in ("CRITICAL","HIGH"),r[0],r[7]))
with Path("docs/phase-9/supplier-records.csv").open("w",encoding="utf8",newline="") as f:
    w=csv.writer(f,lineterminator="\n")
    w.writerow("image tag digest network ecosystem package installed advisory database_severity kev upstream_fixed_events runtime_reachability disposition evidence".split())
    for row in rows:
        w.writerow([chr(39)+v if v.startswith(("=","+","-","@")) else v for v in row])
print(catalog["dateReleased"], len(rows), collections.Counter(x[8] for x in rows),
      collections.Counter(x[9] for x in rows if x[9].startswith("CVE-")))
