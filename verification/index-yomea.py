"""Depuis yomea-android, lancer python verification/index-yomea.py avec yomea-parsers voisin."""
import csv
import re
import subprocess
from pathlib import Path
from urllib.parse import quote


def tracked(root):
    data = subprocess.check_output(["git", "-C", str(root), "ls-files", "-z"])
    return sorted(p for p in data.decode().split("\0") if p.endswith((".kt", ".kts")))


def main():
    app = Path(__file__).resolve().parents[1]
    parsers = app.parent / "yomea-parsers"
    files = {repo.name: tracked(repo) for repo in (app, parsers)}
    docs = app / "docs"
    audit = docs / "audit"
    with (audit / "sources-fr.csv").open(encoding="utf-8-sig", newline="") as stream:
        rows = list(csv.DictReader(stream, delimiter=";"))
    if len(rows) != 108 or len({r["id_source"] for r in rows}) != 108:
        raise ValueError("Vérifier les 108 identifiants historiques")
    lines = ["# Sources françaises · audit du 16 décembre 2026", "",
             "Voir [les preuves par étape](sources-fr.csv) et [les limites](../../CONTEXTE-YOMEA.md). Les liens ouvrent les déclarations Kotlin sur main. L’affichage par défaut ne préjuge pas de la disponibilité."]
    for priority in ("P1", "P2", "P3", "HORS_PERIMETRE"):
        group = [r for r in rows if r["priorite"] == priority]
        lines.extend(["", f"## {priority} · {len(group)}", "",
                      "| Identifiant | Source | Affichage | Catalogue antérieur |", "|---|---|---|---|"])
        for r in group:
            path = r["fichier"].split("/", 1)[1]
            if path not in files[parsers.name]:
                raise ValueError(path)
            url = "https://github.com/Dofsan-creator/yomea-parsers/blob/main/" + quote(path)
            lines.append(f"| [{r['id_source']}]({url}) | {r['nom']} | {r['catalogue_par_defaut']} | {r['catalogue_precedent']} |")
    if sum(line.startswith("| [") for line in lines) != len(rows):
        raise ValueError("Priorité inconnue")
    (audit / "index-fr.md").write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
    with (docs / "index-code.csv").open("w", encoding="utf-8", newline="") as stream:
        writer = csv.writer(stream, delimiter=";", lineterminator="\n")
        writer.writerow(["depot", "ensemble", "fichier", "chemin"])
        for name, paths in files.items():
            print(name, len(paths))
            for path in paths:
                source = re.search(r"(?:^|/)src/([^/]+)/", path)
                writer.writerow([name, source[1] if source else "gradle", Path(path).name, path])


if __name__ == "__main__":
    main()
