-- KALYNO : suppression du mode invité. Un compte est désormais obligatoire.
-- Déjà appliqué sur le projet KALYNO le 2026-12-07 (script rejouable).
-- Les signalements ne s'insèrent plus qu'avec un compte connecté (policy reports_insert_own).
-- Les lectures publiques (capsules, FAQ, messages d'accueil, figures) restent ouvertes au rôle anon :
-- l'appli les lit avec la clé publique seule, y compris pour les comptes connectés.

drop policy if exists reports_insert_anon on public.reports;
revoke insert on public.reports from anon;
