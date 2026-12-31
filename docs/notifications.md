# E-mail obavijesti (Resend)

[Migracija V3](../backend/src/main/resources/db/migration/V3__create_email_notifications.sql) uvodi `email_notifications`. [NotificationService](../backend/src/main/java/hr/fer/zgcustoms/notifications/NotificationService.java) priprema poruku i upisuje je u trajni red unutar transakcije. Ako nedostaje valjana adresa, preskače upis. Jedinstveni ključ sprječava ponovljeni unos iste obavijesti.

[NotificationOutboxWorker](../backend/src/main/java/hr/fer/zgcustoms/notifications/NotificationOutboxWorker.java) preuzima poruke i šalje ih preko Resend API-ja uz `Idempotency-Key`. Prolazne pogreške odgađaju ponovni pokušaj. Trajna pogreška ili iscrpljeni pokušaji vode u stanje `FAILED`.

U reviziji `3b93976` pozivi iz poslovnih tijekova još nisu spojeni na `enqueue`. Samo uključivanje radnika neće stvarati obavijesti pri promjeni statusa servisa.

## Konfiguracija

U lokalnom `.env` ili u okruženju poslužitelja (izvan Gita) postavljaju se:

| Varijabla | Obavezno kad je uključeno | Opis |
| --- | --- | --- |
| `RESEND_ENABLED` | Da (`true`) | Uključuje dostavu e-pošte; zadano `false` kako bi lokalni razvoj i CI radili bez tajni. |
| `RESEND_API_KEY` | Da | Resend API ključ s ovlasti *Sending access* (`re_...`). |
| `RESEND_FROM_ADDRESS` | Da | Adresa pošiljatelja, npr. `ZG Customs <onboarding@resend.dev>` za test ili adresa s verificirane domene. |
| `APP_PUBLIC_URL` | Preporučeno | Ishodište poveznica u porukama. U Composeu ga postavite izričito jer prazna varijabla može nadjačati zadanu vrijednost iz konfiguracije backenda. |

[Integracijski test](../backend/src/test/java/hr/fer/zgcustoms/notifications/NotificationDeliveryIntegrationTests.java) provjerava slanje, obradu pogrešaka i ponovljene zahtjeve preko lokalne simulacije.

## Provjera dostave u kontrolirani sandučić

Za stvarnu provjeru dostave i idempotentnosti prema Resendu pokreni namjenski opt-in test iz mape `backend` (PowerShell):

```powershell
$env:RESEND_API_KEY = "re_..."
$env:RESEND_FROM_ADDRESS = "ZG Customs <onboarding@resend.dev>"
$env:RESEND_LIVE_TEST_TO = "<tvoj-resend-email>"
.\mvnw.cmd -B -ntp test "-Dtest=ResendLiveDeliverySmokeTest"
```

Test šalje jednu stvarnu poruku u kontrolirani sandučić i odmah ponavlja zahtjev s istim `Idempotency-Key` zaglavljem kako bi potvrdio da Resend vraća isti identifikator bez slanja duplikata.
