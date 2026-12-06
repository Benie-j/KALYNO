# KALYNO

Application mobile Android (Kotlin, Jetpack Compose) avec backend Supabase.

## Structure

- `app/` : application Android
- `supabase/` : migrations SQL et Edge Functions
- `.github/workflows/android.yml` : build Android par GitHub Actions

## Build

La compilation est faite par GitHub Actions à chaque push sur `main`.
En local : `./gradlew :app:assembleDebug`

## Sécurité

Aucun secret dans le dépôt (public). Voir `SECURITY.md`.
