# Konfiguracija vanjskih integracija

Za lokalni katalog i [provjeru čiste instalacije](deployment.md#provjera-instalacije) nisu potrebni računi vanjskih pružatelja. [Inicijalizacija](../scripts/init-env.sh) generira lozinke baze i lokalne portove. Za ostale mogućnosti dodajte samo potrebne varijable iz [predloška](../.env.example) u privatnu `.env`. Na VM-u se koristi `~/apps/zg-customs/.env` izvan direktorija objavljene revizije.

[Compose](../compose.yaml) prosljeđuje varijable backendu. Vrijednosti izvezene u ljusci mogu nadjačati datoteku. Ključeve ne stavljajte u `VITE_*`, snimke zaslona, zapisnike ni PR. Za provjeru strukture koristite `docker compose config --quiet`, bez ispisa razriješene konfiguracije.

## Prijava preko OpenID Connecta

| Varijabla | Vrijednost za odabrano okruženje |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | Za prijavu uključiti profil `oidc`. |
| `OIDC_ISSUER` | URL izdavatelja koji objavljuje OIDC konfiguraciju. |
| `OIDC_CLIENT_ID`, `OIDC_CLIENT_SECRET` | Identifikator i tajna povjerljivog web-klijenta istog pružatelja. |
| `OIDC_PUBLIC_URL` | Ishodište preglednika bez završne kose crte, lokalno `http://localhost:8088`, javno `https://zgcustoms.duckdns.org`. |
| `OIDC_SECURE_COOKIE` | `false` samo za lokalni HTTP. Na javnom HTTPS-u `true`. |

Registrirajte povratnu adresu sastavljenu od `OIDC_PUBLIC_URL` i `/api/auth/callback/external`. Za Vite koristite stvarni port razvojnog poslužitelja u obje postavke. `GET /api/auth/provider` treba vratiti `{"enabled":true}`. Zatim provjerite prijavu, odjavu i ponovnu prijavu istim ispitnim računom prema [uputama za OIDC](oidc.md). Odgovor o uključenom pružatelju sam ne dokazuje uspješan povratak iz prijave.

## Resend

| Varijabla | Namjena |
| --- | --- |
| `RESEND_ENABLED` | Zadano `false`. Uključite tek nakon provjere pošiljatelja i primatelja u redu. |
| `RESEND_API_KEY` | Ključ s pravom slanja, potreban za stvarnu dostavu. |
| `RESEND_FROM_ADDRESS` | Adresa pošiljatelja koju Resend dopušta za odabrani račun. |
| `APP_PUBLIC_URL` | Izričito postavite ishodište aplikacije za poveznice u porukama. |

U [vodiču za obavijesti](notifications.md) opisane su simulirana provjera i zaseban test koji šalje stvarnu poruku. Uključivanje radnika omogućuje obradu već upisanih poruka. Poslovni tijek mora pozvati `enqueue` da bi nastala nova poruka.

## Stripe — priprema za PR #102

Izvor je [Jagorov vodič za pretplate u reviziji ec7650c](https://github.com/ZG-Customs/ZG-Customs/blob/ec7650c54dfa54b8a6e677a6e55ecb78cc77ee4c/docs/subscriptions.md). Na polaznoj reviziji `3b93976` nema Stripe modula, migracije pretplata ni prosljeđivanja ovih postavki kroz Compose. Sam upis u `.env` neće uključiti naplatu.

| Varijabla iz PR-a | Namjena |
| --- | --- |
| `STRIPE_ENABLED` | Zadano `false`. Za provjeru koristiti testno okruženje. |
| `STRIPE_SECRET_KEY` | Tajni API ključ testnog računa. |
| `STRIPE_WEBHOOK_SECRET` | Zasebna tajna za provjeru potpisa na `POST /api/webhooks/stripe` za to okruženje. |
| `STRIPE_PRICE_ID` | ID mjesečne cijene kada nema aktivne cijene u `subscription_prices`. |
| `STRIPE_PLAN_AMOUNT`, `STRIPE_PLAN_CURRENCY` | Neobvezni zadani iznos i valuta iz PR-a, `49.00` i `EUR`. |
| `APP_PUBLIC_URL` | Zajedničko ishodište za povratak iz Checkouta i korisničkog portala. |

Nakon spajanja [PR-a #102](https://github.com/ZG-Customs/ZG-Customs/pull/102) usporedite tablicu s objavljenim predloškom, Composeom i migracijama. Provjerite testnu Checkout sesiju i primitak potpisanog događaja. Povratak preglednika sam ne aktivira pretplatu.

## Primjena promjena

Lokalno pokrenite `docker compose up -d --wait` iz korijena projekta. Za promjenu samo postavki backenda na VM-u prvo provjerite uspješnu reviziju i dogovorite kratki prekid. Ako je objava u tijeku ili je baza nedostupna, prvo slijedite [dijagnostiku](deployment.md#dijagnostika).

```bash
root="$HOME/apps/zg-customs"
export APP_VERSION="$(cat "$root/state/current-sha")"
docker compose --project-name zg-customs --env-file "$root/.env" \
  -f "$root/releases/$APP_VERSION/compose.yaml" \
  up -d --no-deps --no-build --wait backend
```

Provjerite spremnost i samo uključene integracije. Ako konfiguracija nije valjana, vratite prethodne privatne vrijednosti i ponovite primjenu. `sync.py` preskače već objavljeni SHA pa sama promjena datoteke neće pokrenuti objavu.
