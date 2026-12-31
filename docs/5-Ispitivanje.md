# 5. Ispitivanje

Poglavlje razlikuje automatizirane testove u repozitoriju, planirane scenarije i datirane rezultate. Odjeljak 5.3 uključuje provjere nakon predaje M1.

## 5.1 Pristup ispitivanju

[BackendIntegrationTests](../backend/src/test/java/hr/fer/zgcustoms/BackendIntegrationTests.java) pokreće Spring Boot na slučajnom portu i provjerava HTTP odgovore te podatke u stvarnoj, zasebnoj PostgreSQL bazi. Migracije se primjenjuju prije provjere kataloga. [Testovi automatizacije](../tests/deployment/test_sync.py) provjeravaju odabir uspješnog CI izvođenja za točan commit i blokiranje postavljanja kada novije izvođenje nije uspješno.

[Provjera web-aplikacije](../tests/deployment/smoke_web.py) dohvaća HTML, JavaScript paket i katalog kroz Caddy te provjerava blokiranje javne dijagnostičke rute. To je HTTP provjera, ne izvršavanje korisničke interakcije u pregledniku. [GitHub Actions konfiguracija](../.github/workflows/ci.yml) povezuje provjere skripti, integracijske testove, izgradnju imageova i pokretanje cijele aplikacije sa svježom bazom.

Ponovljivo lokalno pokretanje i priprema testne baze opisani su u [operativnom vodiču](deployment.md#testiranje-backenda). Testiranje ne smije mijenjati zajedničku produkcijsku bazu. Dokazi izvođenja trebaju se tumačiti uz reviziju, okruženje i datum; ovdje se ne tvrdi da su testovi ponovno izvedeni tijekom uređivanja dokumentacije.

## 5.2 Ispitni slučajevi

### Postojeće automatizirane provjere

| ID    | Scenarij i koraci                                                                                     | Očekivani rezultat                                                                 | Izvor                                                         |
| ----- | ----------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------- | ------------------------------------------------------------- |
| IT-01 | Pokrenuti backend nad migriranom testnom bazom; dohvatiti `/api/service-types` i broj redaka u bazi.  | HTTP 200, četiri zadane kategorije i potvrda PostgreSQL-a.                         | `catalogIsReadFromMigratedPostgresDatabase`                   |
| IT-02 | Pokušati umetnuti kategoriju s postojećim kodom `REGULAR_SERVICE`.                                    | Baza odbija duplikat ograničenjem jedinstvenosti.                                  | `databaseRejectsDuplicateServiceCodes`                        |
| IT-03 | Dohvatiti `/actuator/health/readiness` izravno na testnom backendu.                                   | HTTP 200 i UP bez lozinki, JDBC adrese ili detalja komponenti.                     | `readinessChecksDatabaseWithoutExposingDetails`               |
| IT-04 | Poslati POST na katalog i dohvatiti `/actuator/env`.                                                  | HTTP 405 za nepodržano pisanje i 401 za anonimni pristup konfiguraciji backenda.           | `catalogDoesNotExposeUnauthenticatedWrites`                   |
| IT-05 | Ponoviti prijavu ispitnim identitetom, odbiti callback i provjeriti ovlasti pri registraciji i odobravanju članstva. | Ponavljanje povezuje isti račun, odbijeni callback ne otvara sjednicu, a promjene zahtijevaju odgovarajuće ovlasti. | [AccountAccessIntegrationTests](../backend/src/test/java/hr/fer/zgcustoms/AccountAccessIntegrationTests.java) |
| IT-06 | Unijeti vlastito vozilo, dohvatiti popis i arhivirati vozilo s rezervacijom. Pokušati pristup drugim računom. | Vlasnik vidi svoje aktivne zapise, arhiva čuva vezu s rezervacijom, a tuđi je zapis zaštićen. | [VehicleIntegrationTests](../backend/src/test/java/hr/fer/zgcustoms/VehicleIntegrationTests.java) |
| IT-07 | Urediti vlastiti profil i poslati ID drugog računa. | Spremaju se dopuštena polja vlastitog računa. Nepodudaranje ID-a vraća 409. | `settingsAreScopedToTheSignedInAccount` |
| IT-08 | Zatražiti deaktivaciju bez CSRF tokena, bez potvrde, kao administrator i kao potvrđeni vlasnik. | Samo zadnji zahtjev uspijeva. Sesija prestaje, zapis ostaje, a pristup profilu je odbijen. | `onlyConfirmedOwnerDeletionEndsAccessAndPreservesHistory` |
| IT-09 | Simulirati prihvat, prolaznu i trajnu pogrešku Resenda te ponoviti ključ poruke. | Radnik ponavlja prolazne pogreške i izbjegava dvostruki unos. | [Testovi dostave](../backend/src/test/java/hr/fer/zgcustoms/notifications/NotificationDeliveryIntegrationTests.java) |
| OP-01 | U testu odabira CI rezultata zadati uspješan push na main za točan commit te nepripadajuća izvođenja. | Samo odgovarajuće uspješno izvođenje dopušta postavljanje.                         | `test_accepts_only_successful_main_push_for_exact_commit`     |
| OP-02 | Uz starije uspješno izvođenje zadati novije neuspješno ili nedovršeno ponovno izvođenje.              | Stari uspjeh ne dopušta postavljanje.                                              | `test_latest_failed_or_pending_rerun_blocks_previous_success` |
| OP-03 | Pokrenuti [provjeru instalacije](../tests/deployment/verify-installation.sh) na novom Compose projektu. | Spremnici su spremni, migracije odgovaraju repozitoriju, ST-01 prolazi i katalog je jednak nakon obnove. | [Postupak i opseg](deployment.md#provjera-instalacije) |
| ST-01 | Pokrenuti `smoke_web.py` s osnovnim URL-om testnog Caddyja.                                           | Dostupni HTML, JavaScript i četiri kategorije; javni `/actuator/health` vraća 404. | [HTTP provjera](../tests/deployment/smoke_web.py)             |
| ST-02 | U pregledniku spremiti profil, osvježiti prikaz, odustati od brisanja i zatim potvrditi brisanje testnog računa. Provjeriti i obrasce ostalih uloga. | Profil ostaje spremljen. Samo vlasnik ima mogućnost brisanja. | [Selenium sa simuliranim API-jem](../tests/selenium/test_owner_login.py) |

Oznake identificiraju specifikacije provjera, ne rezultate novog izvođenja. Java metode nalaze se u povezanim integracijskim klasama, a Python metode u testu automatizacije.

Za ST-02 pripremite Chrome te Python okruženje s paketima `pytest` i `selenium`. Iz korijena repozitorija pokrenite sljedeće naredbe.

```bash
(cd frontend && npm ci && npm run build)
python3 -m pytest tests/selenium/test_owner_login.py
```

Test poslužuje lokalni `frontend/dist` i simulira API na povratnoj adresi. Za deaktivaciju koristi se isključivo testni račun.

### Planirane provjere poslovnih tijekova

Za AS04-01 integracijska klasa `AccountAccessIntegrationTests` na PostgreSQL-u provjerava ponovljeno mapiranje OIDC identiteta, odbijeni callback, CSRF, javnu registraciju, odobrenja i granice pristupa. Uspješna prijava kod stvarnog pružatelja provjerava se ručno u PT-01 prema [uputama za OIDC](oidc.md). Tablica opisuje očekivane ishode poslovnih tijekova iz [poglavlja 3](3-Obrasci-uporabe.md).

| ID    | Postupak i ulaz                                                                            | Očekivani rezultat                                                                             |
| ----- | ------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------- |
| PT-01 | Prijaviti isti vanjski identitet dvaput; ponoviti s prekinutom prijavom.                   | Isti lokalni račun; prekinuta prijava ne daje zaštićeni pristup.                               |
| PT-02 | Kao vlasnik poslati rezervaciju za svoje vozilo, zatim za tuđe vozilo.                     | Vlastiti zahtjev spremljen; tuđi odbijen bez promjene baze.                                    |
| PT-03 | Kao voditelj predložiti termin; kao vlasnik prihvatiti, odnosno na drugom zahtjevu odbiti. | Prihvaćanje potvrđuje termin; odbijanje otkazuje zahtjev.                                      |
| PT-04 | Kao nedodijeljeni serviser pokušati mijenjati servis; ponoviti kao dodijeljeni.            | Neovlaštena promjena odbijena; dopuštena promjena trajno spremljena.                           |
| PT-05 | Predložiti dodatne radove; vlasnik odlučuje; pokušati ponovno riješiti istu ponudu.        | Jedna odluka i odgovarajuća obavijest; ponovna odluka ne mijenja ishod.                        |
| PT-06 | Nakon spremanja ponude simulirati nedostupnost e-pošte.                                    | Ponuda ostaje spremljena; ako se prihvati outbox prijedlog, obavijest se može ponovno poslati. |
| PT-07 | Završiti servis s radovima i troškom; pregledati povijest i preuzeti račun.                | Podaci i iznos računa odgovaraju evidenciji.                                                   |
| PT-08 | Pokušati ocjene 0, 1, 5 i 6 te komentar bez ocjene.                                        | Prihvaćene samo ocjene 1–5; komentar bez ocjene odbijen.                                       |
| PT-09 | Odobriti autoservis voditelju, zatim mu pokušati odobriti drugi.                           | Prvi autoservis nastaje; drugi se odbija uz očuvanje postojećih podataka.                      |
| PT-10 | Ukloniti servisera s budućim dodjelama.                                                    | Stari radovi ostaju dostupni; budući poslovi prikazani za preraspodjelu.                       |
| PT-11 | Poslati valjan Stripe događaj dvaput i događaj nevaljana potpisa.                          | Jedna obrada valjanog događaja; nevaljani događaj ne mijenja pretplatu.                        |
| PT-12 | Deaktiviranim računom izravno pozvati zaštićenu rutu.                                      | Zahtjev je odbijen bez obzira na prikaz korisničkog sučelja.                                   |

## 5.3 Provedena ispitivanja i rezultati

[Zapis provjere javnog postavljanja od 27. 10. 2026.](deployment.md#provjera-javnog-postavljanja--27-10-2026) odnosi se na reviziju `a2f9eeb383e40c566f477db2d89f66f668d25080`. Prema tom zapisu sva tri spremnika bila su zdrava, naslovnica i katalog dostupni kroz HTTPS, HTTP preusmjeren na HTTPS, a javni Actuator endpoint vratio je 404. Provjereni su vezivanje internih portova na lokalno sučelje, instalirane skripte, cron i postojanje lokalne sigurnosne kopije.

Isti izvor bilježi raniju provjeru očuvanja podataka nakon ponovnog stvaranja spremnika te obnovu kopije u zasebnoj testnoj bazi; te provjere nisu ponovljene pri navedenom usklađivanju dokumentacije.

**20. 11. 2026.** [CI za df824b4](https://github.com/ZG-Customs/ZG-Customs/actions/runs/44817288193) uspješno je izvršio integracijske provjere IT-01–IT-06 nad PostgreSQL-om, izgradio aplikaciju i pokrenuo je sa svježom bazom. ST-01 je isti dan prošao i na javnoj adresi. [Operativni zapis](deployment.md#provjera-m1) navodi pojedinačne rezultate.

### Provjere nakon M1

| Datum | Provjera | Rezultat i granice |
| --- | --- | --- |
| 26. 12. 2026. | [CI za `3b93976`](https://github.com/ZG-Customs/ZG-Customs/actions/runs/51986882058) | Uspjeli su testovi backenda, izgradnja i provjera aplikacije u Composeu. Workflow ne pokreće ST-02. |
| 28. 12. 2026. | Prijenos PostgreSQL kopije revizije `3b93976` na drugo računalo i obnova u praznoj bazi PostgreSQL 18 | SHA-256 se podudarao. `pg_restore` je završio bez pogreške. U shemi `public` pronađeno je 13 tablica uključujući Flyway, korisnički zapisi i uspješne migracije. Ostaje usporediti podatke i veze prema [#84](https://github.com/ZG-Customs/ZG-Customs/issues/84). |
| 28.–30. 12. 2026. | Azure Activity Log, tri uzastopna dana | Sva tri pokretanja završila su između 17:00:40 i 17:00:50, a oslobađanja VM-a između 22:00:13 i 22:00:15 po zagrebačkom vremenu. Ti događaji sami ne potvrđuju dostupnost aplikacije ni dnevnu izradu kopije. |

## 5.4 Poznati nedostaci i ograničenja ispitivanja

- Integracijski testovi koriste ispitne OIDC identitete. Ručni prolaz PT-01 sa stvarnim računom kod pružatelja ostaje otvoren.
- HTTP provjera ne potvrđuje izvođenje Reacta, dostupnost tipkovnicom ni prilagodljivost prikaza. Za te zahtjeve potrebne su zasebne provjere preglednika.
- Testovi sa simuliranim Resendom ne potvrđuju primitak u stvarnom sandučiću. Stripe još nije na grani `main` u pregledanoj reviziji.
- Probna obnova jedne prenesene kopije ne pokriva redovitu pohranu izvan VM-a ni potpunu usporedbu podataka.
- Politika brisanja, konflikt termina, definicija trajanja servisa i primjena novih cijena još nisu dovoljno određeni za konačne rubne ispitne slučajeve.
