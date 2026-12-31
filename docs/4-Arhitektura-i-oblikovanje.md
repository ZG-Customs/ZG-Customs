# 4. Arhitektura i oblikovanje

ZG Customs ima React/TypeScript klijent, Spring Boot poslužitelj i PostgreSQL bazu. M1 obuhvaća katalog, prijavu, račune, članstva i evidenciju vozila. Nakon M1 dodani su uređivanje profila, deaktivacija vlasnika i obrada e-pošte. Dijagrami poslovne domene predstavljaju planirano proširenje; fizički razmještaj opisan je u [poglavlju 6](6-Postavljanje-instalacija-i-konfiguracija.md).

## 4.1 Ključne arhitekturne odluke

| Postojeće rješenje              | Primjena i posljedice                                                                                     |
| ------------------------------- | --------------------------------------------------------------------------------------------------------- |
| Jedna poslužiteljska aplikacija | Moduli dijele Spring Boot proces i ciklus postavljanja; prikaz komponenti nije mikroservisna arhitektura. |
| Relacijska baza i Flyway        | Verzije sheme prate se migracijama; Hibernate provjerava postojeću shemu.                                 |
| Jedno web-ishodište             | Caddy poslužuje klijent i prosljeđuje relativni `/api` backendu.                                          |
| Docker Compose na jednoj VM     | Tri spremnika dijele domaćina; njegov kvar utječe na cijelu aplikaciju.                                   |

## 4.2 Gradivni blokovi i UML dijagram komponenata

![Slika 4.1. Planirane komponente sustava](./assets/diagrams/4-1-zg-customs-system-CMP.svg)

**Slika 4.1. Planirane komponente sustava** — [PlantUML izvor](./puml/4-1-zg-customs-system-CMP.puml).

| Dio                    | Odgovornost i stanje                                                                         |
| ---------------------- | -------------------------------------------------------------------------------------------- |
| Web-klijent            | Prikazuje katalog, stranice za prijavu, obrasce članstva i vlasnikova vozila. |
| API i katalog          | Implementirani ServiceTypeController i ServiceTypeRepository vraćaju kategorije iz baze.     |
| Računi i autoservisi   | OIDC identiteti, uloge, prijave autoservisa i odluke o članstvu imaju poslužiteljsku obradu.                                             |
| Vozila | Vlasnički API i PostgreSQL podržavaju unos, pregled i arhiviranje. |
| Rezervacije i servisi  | Planirani termini, dodjele, radovi, ponude i ocjene.                                         |
| Dokumenti i statistika | Planirani račun, izvoz termina i agregirani pregledi.                                        |
| Pretplate i obavijesti | Resend ima pozadinskog radnika i trajni red. Stripe još nije uključen u reviziju `3b93976`. |

[`NotificationService.enqueue`](../backend/src/main/java/hr/fer/zgcustoms/notifications/NotificationService.java) sprema poruku u transakciji, a radnik je naknadno šalje preko Resenda. Poslovni moduli još ne pozivaju tu metodu. [Integracijski test](../backend/src/test/java/hr/fer/zgcustoms/notifications/NotificationDeliveryIntegrationTests.java) koristi simulirani Resend. Provjera potpisa Stripe događaja pripada planiranom tijeku pretplata.

## 4.3 Model podataka i oblikovanje razreda

### 4.3.1 ER dijagram i model podataka

![ER dijagram PostgreSQL baze ZG Customs s 12 aplikacijskih tablica i 14 veza stranih ključeva](./assets/diagrams/4-3-1-zg-customs-ER.svg)

**Slika 4.3.1. Fizički model baze nakon migracija V1–V3.** [Otvori cijeli dijagram](./assets/diagrams/4-3-1-zg-customs-ER.svg) · [PlantUML izvor](./puml/4-3-1-zg-customs-ER.puml)

Svaki okvir predstavlja tablicu. Oznake `PK`, `FK` i `UQ` označavaju primarni ključ, strani ključ i jedinstven stupac. Dvije oznake `PK` u istoj tablici označavaju složeni primarni ključ. Zvjezdica označava obvezan stupac. Na krajevima veze kružić označava nulu, crtica jedan, a račva više zapisa.

- **Identitet i uloga.** Kombinacija `users.oidc_issuer` i `users.oidc_subject` jedinstveno određuje vanjski identitet. Jedinstveni indeks na `user_roles.user_id` ograničava korisnika na najviše jednu dodijeljenu ulogu.
- **Prijava autoservisa.** Korisnik može podnijeti više prijava, od kojih najviše jedna smije biti u stanju `PENDING`. Odobrenjem nastaje autoservis. Obvezni i jedinstveni `workshops.manager_id` povezuje ga s jednim voditeljem. Neobvezni i jedinstveni `workshops.application_id` dopušta i postojeće autoservise bez povezane prijave.
- **Članstvo servisera.** Tablica `membership_requests` čuva zahtjeve i odluke. Djelomični jedinstveni indeks na `user_id` dopušta najviše jedan zahtjev u skupu stanja `PENDING` i `ACCEPTED` po korisniku. Tablica `workshop_memberships` čuva prihvaćena članstva, također uz najviše jedan autoservis po korisniku.
- **Vozilo i rezervacija.** Svako vozilo pripada jednom vlasniku. Rezervacija povezuje vozilo s jednim autoservisom i jednom vrstom servisa te može imati više prijedloga zamjenskog termina. Arhiviranje vozila postavlja `archived_at` i čuva postojeće veze s rezervacijama.
- **Katalog vrsta servisa.** Tablica `service_types` sadrži jedinstvenu obveznu šifru (do 32 znaka), obvezan naziv (do 100 znakova) i obvezan opis (do 500 znakova). Početna migracija unosi redovni servis, zamjenu guma, popravak kočnica i dijagnostiku.

- **Red obavijesti.** [V3 – e-pošta](../backend/src/main/resources/db/migration/V3__create_email_notifications.sql) dodaje `email_notifications` bez stranih ključeva. Jedinstveni `deduplication_key` sprečava dvostruki unos. Radnik prati status, broj pokušaja i sljedeći termin slanja. Tehnička tablica `flyway_schema_history` izostavljena je iz dijagrama.

Prethodne migracije su [V1 – katalog vrsta servisa](../backend/src/main/resources/db/migration/V1__create_service_types.sql) i [V2 – računi, autoservisi, vozila i rezervacije](../backend/src/main/resources/db/migration/V2__baza.sql).

### 4.3.2 Reprezentativni UML dijagram razreda

![Slika 4.2. Računi, autoservisi i pretplate](./assets/diagrams/4-3-zg-customs-accounts-domain-CD.svg)

**Slika 4.2. Računi, autoservisi i pretplate** — [PlantUML izvor](./puml/4-3-zg-customs-accounts-domain-CD.puml).

Vanjski identitet povezuje se s lokalnim korisnikom parom `oidcIssuer` i `oidcSubject`. Workshop.managerId referencira User.id; obveznost i jedinstvenost ograničavaju autoservis na jednog voditelja i voditelja na najviše jedan autoservis. Prijava sadrži applicantId; autoservis nastaje tek prihvaćanjem prijave. Stoga WorkshopStatus sadrži ACTIVE i DEACTIVATED, dok PENDING pripada prijavi. Članstvo čuva povijest pristupanja i uklanjanja servisera.

Lokalni račun započinje u stanju `UNREGISTERED`. Vlasnik vozila postaje aktivan pri registraciji, a računi servisera i voditelja ostaju `PENDING` do prihvaćanja članstva odnosno prijave autoservisa. OIDC konfiguracija i inicijalno postavljanje administratora opisani su u [uputama za vanjsku prijavu](oidc.md).

U PostgreSQL-u par `users.oidc_issuer` i `users.oidc_subject` jedinstveno povezuje vanjski identitet s lokalnim računom. Uloge se spremaju u `roles` i `user_roles`, a specijalizacije u `users.specializations`. API mapira uloge `CLIENT` i `WORKSHOP_MANAGER` na `OWNER` i `MANAGER`. Tablica `membership_requests` čuva povijest zahtjeva, a `workshop_memberships` prihvaćena članstva.

![Slika 4.3. Rezervacije i servisna evidencija](<./assets/diagrams/4-3-ZG Customs-service-domain-CD.svg>)

**Slika 4.3. Rezervacije i servisna evidencija** — [PlantUML izvor](./puml/4-3-zg-customs-service-domain-CD.puml).

Booking predstavlja zahtjev, a AppointmentProposal zamjenski termin o kojem odlučuje vlasnik. ServiceJob nastaje nakon potvrde; Assignment bilježi dodjelu, WorkLog radove i vrijeme, a StatusChange promjene statusa. AdditionalWorkOffer ima zaseban životni ciklus. ServiceDocument predstavlja račun, a Review ocjenu i opcionalni komentar.

User i Workshop u servisnom prikazu imaju manji skup atributa nego u modelu računa; predstavljaju iste domenske pojmove, ne dodatne tablice. Različit zapis kontaktnih podataka u tim prikazima još nije konačan ugovor implementacije. Enum tipovi određuju dopuštene vrijednosti, ali sami ne provode ovlasti ni pravila prijelaza. Pohranu vozila i rezervacija prikazuje ER dijagram u 4.3.1. Katalog koristi entitet [ServiceType](../backend/src/main/java/hr/fer/zgcustoms/servicecatalog/ServiceType.java).

## 4.4 Ponašanje tijekom izvođenja

### 4.4.1 Reprezentativni UML sekvencijski dijagram

![Slika 4.4. Rezervacija i dogovor termina](./assets/diagrams/4-4-zg-customs-booking-SD.svg)

**Slika 4.4. Rezervacija i dogovor termina** — [PlantUML izvor](./puml/4-4-zg-customs-booking-SD.puml).

Tijek razrađuje UC-04 i UC-13: unos rezervacije, provjeru vlasništva, odluku voditelja i odgovor vlasnika na novi termin. Pogreška pohrane ne smije rezultirati lažnom potvrdom. Slanje obavijesti slijedi trajnu pohranu promjene.

![Slika 4.5. Dodatni radovi i odluka vlasnika](./assets/diagrams/4-4-zg-customs-additional-work-SD.svg)

**Slika 4.5. Dodatni radovi i odluka vlasnika** — [PlantUML izvor](./puml/4-4-zg-customs-additional-work-SD.puml).

UC-11 i UC-08 odvajaju prijedlog servisera od odluke vlasnika. Ponuda se može riješiti samo dok čeka odgovor. Odbijanje dodatnih radova nije automatsko otkazivanje osnovnog servisa.

## 4.5 Zapisi arhitekturnih odluka

Model životnog ciklusa razdvaja dogovor termina od izvođenja servisa. Sljedeće odluke proizlaze iz [PlantUML modela](./puml/4-5-zg-customs-booking-service-SM.puml) i opisuju planirano poslovno ponašanje.

| Odluka | Razlog i posljedica |
| --- | --- |
| Rezervacija i servis imaju zasebne životne cikluse. | Zahtjev može biti odbijen ili otkazan prije radova. Servis nastaje tek prvom potvrdom rezervacije; ponovno prihvaćanje termina ne stvara drugi servis. |
| Zamjenski termin zahtijeva odluku vlasnika. | Prijedlog voditelja prelazi u stanje čekanja; prihvaćanje potvrđuje rezervaciju, a odbijanje je otkazuje. |
| Početak i završetak servisa imaju uvjete. | Dodijeljeni serviser započinje rad uz potvrđenu rezervaciju. Završetak zahtijeva unesene radove, vrijeme i konačni trošak. |
| Ponuda dodatnih radova ima neovisno stanje. | Pending, Accepted i Rejected opisuju ponudu, a ne zamjenjuju stanja servisa Pending, InProgress i Done. |
| Otkazivanje prije početka čuva zapis. | Model predviđa arhiviranje servisa u stanju Pending kada se rezervacija otkaže. Ne definira otkazivanje nakon početka radova. |
| Promjene pokreću obavijesti. | Odluke i promjene termina pokreću obavijest; promjena statusa servisa uključuje komentar i e-poštu putem Resenda. Završetak omogućuje račun, povijest i ocjenjivanje. |

![Slika 4.6. Životni ciklusi rezervacije i servisa](./assets/diagrams/4-5-zg-customs-booking-service-SM.svg)

**Slika 4.6. Životni ciklusi rezervacije i servisa** — [PlantUML izvor](./puml/4-5-zg-customs-booking-service-SM.puml).

## 4.6 Zajednička pravila oblikovanja (engl. Cross-cutting concerns)

Implementirani frontend koristi relativni API i prikazuje poruku pri neuspjehu dohvata. Caddy blokira javne dijagnostičke rute. Spring Security i poslovne provjere na poslužitelju ograničavaju pristup računima, odlukama i vozilima. Lozinke baze dolaze iz privatne konfiguracije.

Za planirane radnje vrijede poslužiteljska provjera uloge i vlasništva, validacija podataka i atomsko spremanje povezanih promjena. Deaktivirani račun ne smije pristupati zaštićenim radnjama. Identitet podnositelja određuje se iz autentificirane sjednice, ne proizvoljnim korisničkim ID-om iz zahtjeva.

![Slika 4.7. Predloženi korisnički i servisni API](./assets/diagrams/4-6-zg-customs-customer-service-API.svg)

**Slika 4.7. Predloženi korisnički i servisni API** — [PlantUML izvor](./puml/4-6-zg-customs-customer-service-API.puml).

![Slika 4.8. Predloženi upravljački API](./assets/diagrams/4-6-zg-customs-management-API.svg)

**Slika 4.8. Predloženi upravljački API** — [PlantUML izvor](./puml/4-6-zg-customs-management-API.puml).

### Implementirane API rute

Sljedeće rute definirane su u trenutačnom backend kodu. Popis potvrđuje implementaciju kontrolera, a ne provjeru javnog postavljanja.

| Metoda i putanja | Implementacija |
| --- | --- |
| `GET /api/service-types` | [ServiceTypeController](../backend/src/main/java/hr/fer/zgcustoms/servicecatalog/ServiceTypeController.java) |
| `GET /api/auth/provider` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `GET /api/auth/csrf` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `GET /api/me` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `PATCH /api/me` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `DELETE /api/me` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `POST /api/auth/register` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `GET /api/workshops` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `POST /api/workshops/{id}/membership-requests` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `POST /api/workshop-applications` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `GET /api/onboarding/mine` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `GET /api/admin/workshop-applications` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `GET /api/workshops/{id}/membership-requests` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `GET /api/workshops/{id}/mechanics` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `POST /api/admin/workshop-applications/{id}/decision` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `POST /api/membership-requests/{id}/decision` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `DELETE /api/workshops/{id}/memberships/{membershipId}` | [OnboardingController](../backend/src/main/java/hr/fer/zgcustoms/accounts/OnboardingController.java) |
| `GET /api/vehicles` | [VehicleController](../backend/src/main/java/hr/fer/zgcustoms/vehicles/VehicleController.java) |
| `POST /api/vehicles` | [VehicleController](../backend/src/main/java/hr/fer/zgcustoms/vehicles/VehicleController.java) |
| `DELETE /api/vehicles/{id}` | [VehicleController](../backend/src/main/java/hr/fer/zgcustoms/vehicles/VehicleController.java) |

Spring Security dodatno obrađuje `GET /api/auth/login/external`, `GET /api/auth/callback/external` i `POST /api/auth/logout`. Prijava i callback dostupni su uz konfiguriran OAuth 2.0 / OpenID Connect klijent; odjava završava lokalnu sjednicu. Za izmjene podataka koristi se CSRF zaštita. [SecurityConfig](../backend/src/main/java/hr/fer/zgcustoms/accounts/SecurityConfig.java) definira ove rute i pravila pristupa.

Za `PATCH /api/me` sučelje šalje `expectedAccountId`. Ako se račun u sesiji u međuvremenu promijenio, poslužitelj vraća 409. Za `DELETE /api/me` obvezni su podudarni ID i potvrda aktivnog vlasnika. Poslužitelj postavlja status `DEACTIVATED` i prekida sesiju. [UC-23](3-Obrasci-uporabe.md) opisuje zadržavanje podataka.

Vozila podržavaju popis, unos i arhiviranje. Uređivanje vozila, rezervacije, radni nalozi, dodatne ponude, računi, ocjene, statistika i Stripe nemaju dovršene rute u ovoj reviziji. Resend koristi izlazne HTTP pozive iz pozadinskog radnika. Dijagrami poslovnih API-ja prikazuju ciljani opseg.

## 4.7 Arhitekturni rizici i tehnički dug

| Rizik ili nedovršeni dio                           | Posljedica                                                                                           |
| -------------------------------------------------- | ---------------------------------------------------------------------------------------------------- |
| Jedna VM i lokalne kopije | Dnevne kopije dijele disk sa sustavom. Jednokratni prijenos kopije na drugo računalo ne osigurava redovitu vanjsku pohranu. |
| Ovlasti budućih poslovnih ruta                 | Pri uvođenju rezervacija i radnih naloga treba provjeriti vlasništvo i pripadnost autoservisu.                       |
| Neusuglašena pravila brisanja, termina i pretplata | Implementacija i ispitivanja tih rubnih slučajeva ovise o dodatnim odlukama.                         |
| Migracije bez automatskog povrata                  | Vraćanje starog aplikacijskog imagea ne vraća prethodnu shemu baze.                                  |
