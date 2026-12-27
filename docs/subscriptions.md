# Pretplate autoservisa (Stripe)

Backend implementira mjesečne kartične pretplate autoservisa putem Stripe Checkouta, Stripe Billing Portala i potpisanih Stripe webhook događaja (`V4__create_subscriptions.sql`). Korištenje platforme za vlasnike vozila ostaje u potpunosti besplatno, a sirovi kartični podaci nikada se ne spremaju u aplikaciju.

## API rute

| Metoda i ruta | Ovlasti | Opis |
| --- | --- | --- |
| `GET /api/workshops/{id}/subscription` | Aktivni voditelj vlastitog autoservisa | Vraća trenutno stanje pretplate (`ACTIVE`/`INACTIVE`), Stripe status, `entitled`, `cancelAtPeriodEnd`, `currentPeriodEnd`, `hasBillingAccount` i aktivnu cijenu plana. |
| `POST /api/workshops/{id}/subscription/checkout-session` | Aktivni voditelj vlastitog autoservisa (+ CSRF) | Kreira Stripe Checkout sesiju (`mode=subscription`) i vraća `{ sessionId, url }`. Ne aktivira pretplatu prije potvrde webhooka. |
| `POST /api/workshops/{id}/subscription/portal-session` | Aktivni voditelj vlastitog autoservisa (+ CSRF) | Kreira Stripe Billing Portal sesiju za upravljanje pretplatom i načinom plaćanja te vraća `{ sessionId, url }`. |
| `POST /api/webhooks/stripe` | Stripe potpis (`Stripe-Signature`) | Provjerava HMAC-SHA256 potpis nad izvornim tijelom zahtjeva, deduplicira događaje po `stripe_event_id` i transakcijski ažurira `workshop_subscriptions`. |

## Konfiguracija

U lokalnom `.env` ili u okruženju poslužitelja (izvan Gita) postavljaju se:

| Varijabla | Obavezno kad je uključeno | Opis |
| --- | --- | --- |
| `STRIPE_ENABLED` | Da (`true`) | Uključuje Stripe naplatu; zadano `false` kako bi lokalni razvoj i CI radili bez tajni. |
| `STRIPE_SECRET_KEY` | Da | Stripe tajni ključ (`sk_test_...` za testno okruženje). |
| `STRIPE_WEBHOOK_SECRET` | Da | Tajna potpisivanja webhook endpointa (`whsec_...`). |
| `STRIPE_PRICE_ID` | Da (ako nema zapisa u `subscription_prices`) | Identifikator mjesečne cijene u Stripeu (`price_...`). |
| `STRIPE_PLAN_AMOUNT` | Ne | Zadani prikazani iznos mjesečne pretplate ako tablica `subscription_prices` nema aktivnog zapisa (`49.00`). |
| `STRIPE_PLAN_CURRENCY` | Ne | Zadana valuta plana (`EUR`). |
| `APP_PUBLIC_URL` | Ne | Javna baza URL-a za `success_url`, `cancel_url` i `return_url` (zadano `OIDC_PUBLIC_URL` ili `http://localhost:8088`). |

## Provjera u Stripe testnom načinu rada

Za provjeru kreiranja kupca i mjesečne Checkout sesije prema pravom Stripe testnom API-ju pokreni opt-in test iz mape `backend` (PowerShell):

```powershell
$env:STRIPE_SECRET_KEY = "sk_test_..."
$env:STRIPE_PRICE_ID = "price_..."
.\mvnw.cmd -B -ntp test "-Dtest=StripeLiveTestModeSmokeTest"
```
