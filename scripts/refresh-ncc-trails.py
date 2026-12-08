#!/usr/bin/env python3
"""Refresh the local NCC trail catalog from the public ArcGIS layer."""
import collections
import datetime
import json
import subprocess
from pathlib import Path
from urllib.parse import urlencode

SOURCE = "https://services2.arcgis.com/WLyMuW006nKOfa5Z/arcgis/rest/services/NCC_Paths_and_Trails/FeatureServer/1"
FIELDS = "OBJECTID,TRAIL_NAME,TRAIL_NAME_FR,TRAIL_NUMB,HIKING,DIFFICULTY,SEASON,OWNER"
DIFFICULTIES = {
    "Easy / Facile": "EASY",
    "Moderate / Modéré": "MODERATE",
    "Difficult / Difficile": "DIFFICULT",
    "Most Difficult / Très difficile": "VERY_DIFFICULT",
}
SEASONS = {
    "Year-Round / Toute l'année": "YEAR_ROUND",
    "Summer / Été": "SUMMER",
    "Winter / Hiver": "WINTER",
}
UNKNOWN = {"", "n/a", "unknown / inconnu", "unknown", "inconnu", "null"}


def fetch():
    features = []
    while True:
        params = urlencode({
            "where": "HIKING='Y' AND OWNER=3 AND TRAIL_NAME IS NOT NULL",
            "outFields": FIELDS,
            "returnGeometry": "true",
            "outSR": 4326,
            "geometryPrecision": 6,
            "resultRecordCount": 500,
            "resultOffset": len(features),
            "orderByFields": "OBJECTID",
            "f": "json",
        })
        response = subprocess.run(["curl", "-fsSL", "--max-time", "30", f"{SOURCE}/query?{params}"], check=True, capture_output=True)
        page = json.loads(response.stdout)
        if "features" not in page or "error" in page:
            raise RuntimeError("NCC query failed")
        features.extend(page["features"])
        if not page.get("exceededTransferLimit"):
            return features
        if not page["features"]:
            raise RuntimeError("NCC returned an incomplete page")


def convert(features):
    records = []
    for feature in features:
        a = feature["attributes"]
        if a.get("HIKING") != "Y" or a.get("OWNER") != 3:
            continue
        name = (a.get("TRAIL_NAME") or "").strip()
        if name.lower() in UNKNOWN:
            name = (a.get("TRAIL_NAME_FR") or "").strip()
        difficulty = DIFFICULTIES.get(a.get("DIFFICULTY"))
        season = SEASONS.get(a.get("SEASON"))
        paths = feature.get("geometry", {}).get("paths", [])
        point = next((path[0] for path in paths if path), None)
        if name.lower() in UNKNOWN or not difficulty or not season or not point:
            continue
        lon, lat = point[:2]
        if not (-180 <= lon <= 180 and -90 <= lat <= 90):
            continue
        records.append({
            "id": f"ncc-{a['OBJECTID']}",
            "name": name,
            "difficulty": difficulty,
            "season": season,
            "latitude": round(lat, 6),
            "longitude": round(lon, 6),
        })
    counts = collections.Counter(r["name"].casefold() for r in records)
    for record in records:
        if counts[record["name"].casefold()] > 1:
            record["name"] += f" (NCC #{record['id'][4:]})"
    if not records or len({r["id"] for r in records}) != len(records):
        raise RuntimeError("No usable NCC records or duplicate source IDs")
    return sorted(records, key=lambda r: int(r["id"][4:]))


def main():
    records = convert(fetch())
    output = Path(__file__).resolve().parents[1] / "src/main/resources/data/ncc-trails.json"
    # One record per line makes catalog updates easy to review.
    metadata = {"source": SOURCE, "retrievedOn": datetime.date.today().isoformat()}
    header = json.dumps(metadata, ensure_ascii=False)[:-1]
    content = header + ', "records": [\n' + ",\n".join("  " + json.dumps(r, ensure_ascii=False) for r in records) + "\n]}\n"
    output.write_text(content, encoding="utf-8")
    print(f"Saved {len(records)} NCC trail segments")


if __name__ == "__main__":
    main()
