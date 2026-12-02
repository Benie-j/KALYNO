#!/data/data/com.termux/files/usr/bin/bash
set -Eeuo pipefail

REPO="$HOME/KALYNO"
PATCH="$REPO/kalyno-figures-reperes1.patch"
MIGRATION="supabase/migrations/20261202_capsule_figure_placements_v.sql"
BACKUP="$HOME/KALYNO-backup-figures-$(date +%Y%m%d-%H%M%S).tar.gz"
TEMP_PATCH="$HOME/kalyno-figures-reconciliation.patch"

cd "$REPO"

fail() { echo "ERREUR : $*" >&2; exit 1; }

[ -f "$PATCH" ] || fail "Patch introuvable : $PATCH"
[ "$(git branch --show-current)" = "main" ] || fail "La branche active doit être main."

# Le patch peut être non suivi, mais aucune autre modification locale
# ne doit être écrasée.
DIRTY=$(git status --porcelain --untracked-files=all |
  grep -vF '?? kalyno-figures-reperes1.patch' || true)

[ -z "$DIRTY" ] || {
  echo "$DIRTY"
  fail "Modifications locales détectées. Réconciliation interrompue."
}

echo "=== 1. Sauvegarde complète ==="
tar -czf "$BACKUP" -C "$HOME" KALYNO
echo "Sauvegarde : $BACKUP"

BASE=""

rollback() {
  code=$?
  if [ "$code" -ne 0 ] && [ -n "$BASE" ]; then
    echo
    echo "ÉCHEC : restauration de l'état Git avant réconciliation..."
    git reset --hard "$BASE" || true

    # Supprime uniquement les fichiers créés par ce patch
    # qui n'existaient pas dans le commit de départ.
    for file in \
      app/src/main/java/ci/kalyno/app/ui/explorer/FigureMarkers.kt \
      app/src/test/java/ci/kalyno/app/ui/explorer/FigureMarkersTest.kt \
      "$MIGRATION"; do
      if ! git cat-file -e "$BASE:$file" 2>/dev/null; then
        rm -f "$file"
      fi
    done

    echo "Restauration Git terminée."
    echo "Sauvegarde complète conservée : $BACKUP"
  fi
  exit "$code"
}
trap rollback EXIT

echo "=== 2. Actualisation de main ==="
git fetch origin main
git merge --ff-only origin/main
BASE=$(git rev-parse HEAD)

echo "Commit de départ : $BASE"

echo "=== 3. Lecture et filtrage du patch réel ==="

python3 - "$PATCH" "$TEMP_PATCH" "$REPO" <<'PY'
import pathlib
import sys

patch_file = pathlib.Path(sys.argv[1])
output_patch = pathlib.Path(sys.argv[2])
repo = pathlib.Path(sys.argv[3])

content = patch_file.read_text(encoding="utf-8")
sections = content.split("diff --git ")[1:]

if not sections:
    raise SystemExit("Patch vide ou format Git invalide.")

skip = {
    "app/src/main/java/ci/kalyno/app/ui/explorer/LessonBlocks.kt"
}

replace_exact = {
    "app/src/main/java/ci/kalyno/app/ui/explorer/FigureMarkers.kt",
    "app/src/test/java/ci/kalyno/app/ui/explorer/FigureMarkersTest.kt",
}

required = {
    "app/src/main/java/ci/kalyno/app/data/SupabaseLearningRepository.kt",
    "app/src/main/java/ci/kalyno/app/ui/explorer/LearningContentCache.kt",
    "app/src/test/java/ci/kalyno/app/data/LearningFiguresTest.kt",
    "supabase/migrations/20261202_capsule_figure_placements_v.sql",
    *replace_exact,
    *skip,
}

seen = set()
remaining = []

for section in sections:
    lines = section.splitlines()
    header = lines[0]
    if " b/" not in header:
        raise SystemExit("En-tête Git invalide : " + header)

    path = header.split(" b/", 1)[1]
    seen.add(path)

    if path in skip:
        print("Déjà intégré, ignoré :", path)
        continue

    if path in replace_exact:
        added = []
        inside_hunk = False

        for line in lines[1:]:
            if line.startswith("@@"):
                inside_hunk = True
                continue
            if not inside_hunk:
                continue
            if line.startswith("+++"):
                continue
            if line.startswith("+"):
                added.append(line[1:])
            elif line.startswith("\\ No newline"):
                continue

        if not added:
            raise SystemExit("Contenu absent du patch : " + path)

        destination = repo / path
        destination.parent.mkdir(parents=True, exist_ok=True)
        destination.write_text("\n".join(added) + "\n", encoding="utf-8")
        print("Contenu exact du patch installé :", path)
        continue

    remaining.append("diff --git " + section)

missing = required - seen
if missing:
    raise SystemExit("Fichiers absents du patch : " + ", ".join(sorted(missing)))

output_patch.write_text("\n".join(remaining) + "\n", encoding="utf-8")
print("Autres modifications conservées dans le patch filtré.")
PY

echo "=== 4. Application des autres modifications ==="
git apply --3way "$TEMP_PATCH"

echo "=== 5. Contrôle du diff ==="
git diff --check
git status --short
git diff --stat

echo "=== 6. Tests Android ==="
if [ -x ./gradlew ] && command -v java >/dev/null 2>&1; then
  ./gradlew testDebugUnitTest
else
  echo "Tests locaux ignorés : Java ou Gradle Wrapper indisponible."
  echo "Les tests devront être exécutés par GitHub Actions."
fi

echo
echo "=== RÉCONCILIATION TERMINÉE ==="
echo "Sauvegarde : $BACKUP"
echo "Migration SQL ajoutée, NON exécutée."
echo "Aucun commit ni push effectué."
echo "Aucune modification Supabase appliquée."

trap - EXIT
