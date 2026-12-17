# E-mail obavijesti (Resend)

Backend koristi transakcijski outbox (`email_notifications`, migracija `V3__create_email_notifications.sql`) i pozadinski radnik (`NotificationOutboxWorker`) za slanje obavijesti putem Resend REST API-ja (`POST /emails`). Poslovne promjene i zapis za slanje spremaju se u istoj transakciji baze; neuspjela dostava e-pošte ne poništava poslovnu radnju, već se bilježi s eksponencijalnim ponavljanjem i zaglavljem `Idempotency-Key` kako ponovni pokušaji ne bi slali duplikate.

## Konfiguracija

U lokalnom `.env` ili u okruženju poslužitelja (izvan Gita) postavljaju se:

| Varijabla | Obavezno kad je uključeno | Opis |
| --- | --- | --- |
| `RESEND_ENABLED` | Da (`true`) | Uključuje dostavu e-pošte; zadano `false` kako bi lokalni razvoj i CI radili bez tajni. |
| `RESEND_API_KEY` | Da | Resend API ključ s ovlasti *Sending access* (`re_...`). |
| `RESEND_FROM_ADDRESS` | Da | Adresa pošiljatelja, npr. `ZG Customs <onboarding@resend.dev>` za test ili adresa s verificirane domene. |
| `APP_PUBLIC_URL` | Ne | Javna baza URL-a za akcijske poveznice u porukama (ako nije postavljena, koristi `OIDC_PUBLIC_URL`, odnosno `http://localhost:8088`). |

## Provjera dostave u kontrolirani sandučić

Za stvarnu provjeru dostave i idempotentnosti prema Resendu pokreni namjenski opt-in test iz mape `backend` (PowerShell):

```powershell
$env:RESEND_API_KEY = "re_..."
$env:RESEND_FROM_ADDRESS = "ZG Customs <onboarding@resend.dev>"
$env:RESEND_LIVE_TEST_TO = "<tvoj-resend-email>"
.\mvnw.cmd -B -ntp test "-Dtest=ResendLiveDeliverySmokeTest"
```

Test šalje jednu stvarnu poruku u kontrolirani sandučić i odmah ponavlja zahtjev s istim `Idempotency-Key` zaglavljem kako bi potvrdio da Resend vraća isti identifikator bez slanja duplikata.
