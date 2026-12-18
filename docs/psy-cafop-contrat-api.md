# Préparation CAFOP-IA CIV : contrat API attendu par l'application Android

État relevé le 17/12/2026 (lecture seule de la base). Ce document décrit ce que l'application lit
aujourd'hui et ce qui manque côté Supabase. Aucune migration n'est incluse : elles restent à écrire séparément.

## Ce que l'application consomme (inchangé)

- `psy_categories` : `id, level_id, slug, title, is_active, position` (filtre `is_active=true`).
- `psy_test_overview_v` : `id, category_id, difficulty, title, instructions, time_limit_seconds, question_count, status`
  (filtre `status=published` et `question_count>0`).
- `psy_questions` : `id, test_id, position, prompt, figure_id, choices[{text, figure_id}], correct_index, explanation, points`.
- `psy_personality_responses` : écriture des réponses d'un questionnaire de personnalité (sans score).
- `psy_attempts` : écriture d'une tentative d'aptitude ; le trigger `psy_attempts_score` recalcule le score avec `correct_index`.

## Champs facultatifs lus si présents (n'existent pas encore)

| Où | Champ | Rôle côté Android |
|---|---|---|
| `psy_tests` / `psy_categories` | `format` : `aptitude` ou `personality` | Choisit l'interface. Absent : aptitude. Valeur inconnue : test masqué. Le test prime sur la catégorie. |
| `psy_tests` | `source` (texte) | Provenance affichée dans la liste et à l'écran de départ. |
| `psy_questions` | `scale` : liste de `{value, label}` | Échelle de réponses d'un questionnaire. À défaut, l'ordre de `choices` sert d'échelle (valeurs 1, 2, 3…). |
| `psy_questions` | `dimension` (texte lisible) | Rattache l'énoncé à une dimension (persévérance, stress…). Sans dimension sur toutes les questions : aucun bilan. |
| `psy_questions` | `reverse` (booléen) | Énoncé inversé : l'échelle est inversée dans le bilan. |

Pour que ces champs soient visibles dans l'application, la vue `psy_test_overview_v` doit les exposer (`format`, `source`).
`select=*` est utilisé : ajouter des colonnes ne casse pas l'application.

## Ce qui reste à faire pour voir le format personnalité en production

1. **Enregistrement des réponses : résolu le 17/12/2026.** La table `psy_personality_responses`
   (`client_attempt_id, user_id, test_id, level_id, test_title, answers, finished_at`) a été créée
   (migration `20261217_psy_personality_responses.sql`) : RLS par utilisateur, aucun trigger de score, unicité
   `(user_id, client_attempt_id)`. L'application envoie les réponses à la fin du questionnaire, après les avoir gardées
   sur le téléphone ; en cas de coupure, l'envoi est repris au prochain chargement. `answers` contient l'indice de
   l'option choisie pour chaque énoncé, dans l'ordre des questions. « Revoir mes réponses » puis « Terminer »
   crée une nouvelle ligne (historique), « Recommencer » aussi.
2. **`correct_index` des questionnaires** : la colonne reste obligatoire côté base. Elle est ignorée par l'application
   pour le format personnalité ; l'administration doit y mettre une valeur neutre (0) tant que la contrainte existe.
3. **Contenu.** Les 6 catégories de `TLE_A3` sont toutes `is_active = false` et aucun test n'est `published`.
   L'application affiche donc l'état « Aucun test disponible ». Aucune catégorie ni aucun test ne porte de provenance CAFOP-IA CIV.
4. **Historique.** Les tentatives d'aptitude existantes ne sont pas modifiées. `psy_performance_v` ne couvre que l'aptitude.
