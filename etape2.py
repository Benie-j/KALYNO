from pathlib import Path

CHEMIN = Path("app/src/main/java/ci/kalyno/app/ui/explorer/LearningContentCache.kt")
s = CHEMIN.read_text(encoding="utf-8")

if "vectorSpec" in s:
    raise SystemExit("Étape 2 déjà appliquée : rien à faire.")

def remplacer(texte, ancien, nouveau, nom):
    if texte.count(ancien) != 1:
        raise SystemExit(f"STOP ({nom}) : code attendu introuvable ou en double. Rien n'a été modifié.")
    return texte.replace(ancien, nouveau)

# 1) Écriture dans le cache
s = remplacer(s,
"""        put("placementIds", JSONArray(fig.placementIds.toList()))
    }
""",
"""        put("placementIds", JSONArray(fig.placementIds.toList()))
        put("vectorSpec", fig.vectorSpec ?: JSONObject.NULL)
    }
""", "encodeFigure")

# 2) Lecture du cache (anciens caches sans vectorSpec : champ absent = image classique)
s = remplacer(s,
"""            storagePath = o.getString("storagePath"),""",
"""            storagePath = o.optString("storagePath", ""),""", "decodeFigure (storagePath)")

s = remplacer(s,
"""                (0 until array.length()).mapNotNull { array.optString(it).takeIf { id -> id.isNotBlank() } }.toSet()
            }.orEmpty()
        )""",
"""                (0 until array.length()).mapNotNull { array.optString(it).takeIf { id -> id.isNotBlank() } }.toSet()
            }.orEmpty(),
            vectorSpec = if (o.isNull("vectorSpec")) null else o.optString("vectorSpec").takeIf { it.isNotBlank() }
        )""", "decodeFigure (vectorSpec)")

CHEMIN.write_text(s, encoding="utf-8")
print("Étape 2 appliquée : le cache hors-ligne conserve les figures vectorielles.")
