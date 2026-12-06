# SignalHub — logowanie, role, motyw i lokalizacja

Dokument opisuje warstwę **tożsamości (JWT + role USER/ADMIN)**, **operacje
administracyjne** (w tym kasowanie artykułów), **motyw jasny/ciemny** oraz
**pełną lokalizację PL**. Stan na 2026-11-16.

---

## 1. Architektura tożsamości

```
            ┌────────────┐   publiczne GET-y (bez tokenu)
  Angular ──┤  Gateway   ├─────────────────────────────► ArticleService / CompanyService
  (token w  │  :8080     │                                 (resource-like)
 localStorage)│          │   operacje admina (Bearer JWT, rola ADMIN)
            │ JwtAuthFilter│──── 401 brak/zły token / 403 USER / przepuszcza ADMIN
            └─────┬──────┘
                  │ /api/v1/auth/**
                  ▼
            ┌────────────┐
            │ AuthService│  register / login, BCrypt, podpis JWT (HS256)
            │  :8085     │  tabela app_user, baza `auth`
            └────────────┘
```

Zdecydowano o **prostym JWT + osobnym Authservice** zamiast ciężkiego BFF +
Spring Authorization Server — bez watchlisty i powiadomień.

### Model dostępu
Publiczny jest **tylko ekran główny (landing)** oraz strona logowania. Wejście
do właściwej aplikacji (pulpit, spółki, newsy, widok spółki, widok artykułu)
wymaga zalogowania (rola **USER**). Operacje administracyjne (import,
przetwarzanie, kasowanie, edycja danych) wymagają roli **ADMIN**. Dzięki temu
rola USER ma realne znaczenie: odblokowuje przeglądanie aplikacji.

### Współdzielony sekret
AuthService **podpisuje** token, Gateway go **waliduje** — oba czytają ten sam
`JWT_SECRET` (env). Muszą być identyczne, inaczej każdy token jest odrzucany.

---

## 2. AuthService (Spring Boot 4.0.6, Java 25, port 8085)

Baza `auth` w PostgreSQL, tabela `app_user` (UUID, `username` unikatowy,
`password_hash` BCrypt, `role` = USER|ADMIN, `created_at`).

### Endpointy
| Metoda | Ścieżka | Opis | Odpowiedź |
|---|---|---|---|
| POST | `/api/v1/auth/register` | Rejestracja (zawsze rola **USER**) | `{ token, username, role }` |
| POST | `/api/v1/auth/login` | Logowanie | `{ token, username, role }` |

Walidacja: `username` min. 3 znaki, `password` min. 6. Zajęta nazwa → **409**,
błędne dane logowania → **401**.

### Konto admina
`AdminSeeder` (CommandLineRunner) tworzy konto ADMIN przy starcie, jeśli nie
istnieje — z `APP_ADMIN_USERNAME` / `APP_ADMIN_PASSWORD`. Rejestracja przez API
**nie** nadaje roli ADMIN (nie da się jej uzyskać z zewnątrz).

### Token (JWT, HS256)
`sub` = username, claim `role` = USER|ADMIN, `iat`, `exp` (domyślnie 24 h,
`jwt.expiration-ms`).

---

## 3. Bramkowanie na Gatewayu (`JwtAuthFilter`)

GlobalFilter (order −1, przed routingiem). Publiczne GET-y przechodzą bez
logowania. Wymaganie **ważnego tokenu z rolą ADMIN** dla:

- `POST /api/v1/import/**`
- `POST /api/v1/article/reprocess`, `/match`, `/analyse`, `GET /article/fetch/**`
- `DELETE /api/v1/article/{id}` — kasowanie artykułu
- zapisy (POST/PUT/DELETE/PATCH) na `company`, `alias`, `company-chart-mapping`

Zachowanie: brak/zły token → **401**, token USER → **403**, token ADMIN →
przepuszczony. `OPTIONS` (preflight CORS) zawsze przechodzi.

---

## 4. Kasowanie artykułu (operacja admina)

- **Backend:** `DELETE /api/v1/article/{id}` (ArticleController) → serwis kasuje
  w jednej transakcji powiązania (`article_company_link`) i sam artykuł. Zwraca **204**.
- **Gateway:** bramkowane jak wyżej (tylko ADMIN).
- **Frontend:** czerwony przycisk „Usuń artykuł" w stopce strony artykułu,
  widoczny tylko dla admina. Potwierdzenie `confirm()` (operacja nieodwracalna),
  po sukcesie przekierowanie na `/news`.
- **Spójność:** `GET /article/{id}` nieistniejącego artykułu zwraca teraz **404**
  (wcześniej 500 przez `.get()` na pustym `Optional`).

---

## 5. Warstwa frontendowa (Angular 18)

| Element | Plik | Rola |
|---|---|---|
| `LandingComponent` | `features/landing/` | publiczny ekran główny (hero + CTA + kafelki funkcji); `/` |
| `AuthService` | `core/services/auth.service.ts` | token w localStorage, dekoduje JWT, sygnały `isLoggedIn` / `isAdmin` / `currentUser` |
| `authInterceptor` | `core/interceptors/auth.interceptor.ts` | dokleja `Authorization: Bearer <token>` do wywołań API |
| `authGuard` | `core/guards/auth.guard.ts` | wymaga zalogowania (każda rola) na pulpicie/spółkach/newsach/widokach (redirect na `/login?redirect=…`) |
| `adminGuard` | `core/guards/admin.guard.ts` | chroni trasy `import`, `reprocess`, `company/:isin/admin` |
| `LoginComponent` | `features/auth/` | wspólny ekran logowania + rejestracji; po sukcesie wraca na `redirect` lub `/pulpit` |
| nawigacja + stopka | `app.component.*` | linki aplikacji tylko po zalogowaniu, linki admina tylko dla ADMIN; chip użytkownika + „Wyloguj"; globalna stopka z autorem (**Michał Kobryń**) |

### Trasy
- `/` → landing (publiczne), `/login` → logowanie (publiczne)
- `/pulpit`, `/spolki`, `/news`, `/company/:isin`, `/company/:isin/news`, `/article/:id` → `authGuard`
- `/import`, `/reprocess`, `/company/:isin/admin` → `adminGuard`

Gating po stronie frontu to UX i wygoda — realne zabezpieczenie operacji admina
jest na Gatewayu (publiczne endpointy odczytu i tak pozostają dostępne dla
każdego, kto zna API; apka po prostu ich nie pokazuje bez logowania).

---

## 6. Motyw jasny / ciemny

- **`ThemeService`** (`core/services/theme.service.ts`): sygnał `theme`
  (`dark` | `light`), zapis w `localStorage` (per przeglądarka, działa też dla
  niezalogowanych), `effect` ustawia `data-theme` na `<html>`. Domyślnie ciemny.
- **Zmienne CSS:** `styles.scss` definiuje paletę jako `var(--…)` dla `:root`
  (ciemny) i `:root[data-theme="light"]` (jasny). Komponenty mapują swoje lokalne
  zmienne SCSS na te `var(--…)`, więc przełączenie działa w całej aplikacji bez
  przebudowy.
- **Widgety TradingView** (mini-sparkline, wykres spółki, wykres na pulpicie,
  **pasek notowań / ticker tape**) są świadome motywu: przerysowują się z
  `theme/colorTheme` zgodnym z aktualnym motywem przy każdym przełączeniu.
  `TvWidgetComponent` wymusza `colorTheme` centralnie, więc pasek notowań nie
  odstaje kolorami od reszty; na krawędziach ma delikatne wygaszenie.
- Przełącznik: ikona słońce/księżyc w nawigacji.

---

## 7. Lokalizacja (pełne PL)

`app.config.ts` rejestruje polski locale i ustawia `LOCALE_ID='pl'`, dzięki
czemu `DatePipe` renderuje daty po polsku (`MMM` → „lis", `MMMM` → „listopada")
zamiast angielskich („Nov"). Etykiety UI są po polsku; nieformalne nazwy
(np. „JAZDA") zastąpiono profesjonalnymi („Uruchom przetwarzanie").

---

## 8. Konfiguracja i uruchomienie

### Zmienne środowiskowe (`.env`)
```
POSTGRES_PASSWORD=…
JWT_SECRET=…            # współdzielony: AuthService podpisuje, Gateway waliduje
ADMIN_USERNAME=admin
ADMIN_PASSWORD=…        # ZMIEŃ na produkcji
```

### Lokalnie (z nakładką dev — porty na hoście)
```
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d
```
Gateway → `localhost:18080`, AuthService → `localhost:18085`, front → `localhost:4200`.

### Obrazy
CI (`.github/workflows/release.yml`) buduje m.in. obraz `authservice` na tagu `v*`.

### Uwaga wdrożeniowa (serwer)
Baza `auth` tworzy się z `db/init.sql` tylko na świeżym wolumenie Postgresa.
Na istniejącym serwerze trzeba raz ręcznie: `CREATE DATABASE auth;`.

---

## 9. Przetestowane (end-to-end)

| Scenariusz | Wynik |
|---|---|
| login admin / register USER przez Gateway | ✅ token + rola |
| `POST /article/reprocess` bez tokenu / USER / ADMIN | 401 / 403 / 202 |
| `DELETE /article/{id}` bez tokenu / USER / ADMIN | 401 / 403 / 204 |
| `GET` skasowanego / nieistniejącego artykułu | 404 |
| motyw jasny/ciemny + przerysowanie wykresów TradingView | ✅ |
| daty po polsku (np. „16 listopada 2026, 07:10") | ✅ |
| przycisk „Usuń artykuł" i linki admina widoczne tylko dla admina | ✅ |
