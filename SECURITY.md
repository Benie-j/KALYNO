# Sécurité

## Signaler une vulnérabilité

Merci de ne pas ouvrir de ticket public. Utilise l'onglet **Security** du dépôt, puis
**Report a vulnerability** (signalement privé GitHub).

## Règles du projet

- Aucun secret dans le dépôt : clés API, jetons, clé `service_role` Supabase et keystore de signature
  vivent dans les secrets GitHub Actions ou Supabase.
- L'application ne contient que la clé publique Supabase ; l'accès aux données repose sur la RLS.
- Les clés d'IA (Gemini, Groq) restent dans les secrets de l'Edge Function, jamais dans l'appli.
