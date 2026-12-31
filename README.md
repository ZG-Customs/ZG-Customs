# ZG Customs

🚗 **Web platforma za naručivanje vozila na servis, praćenje radova i upravljanje autoservisima.**

ZG Customs razvija šesteročlani studentski tim u sklopu kolegija [Programsko inženjerstvo](https://www.fer.unizg.hr/predmet/proinz) na Fakultetu elektrotehnike i računarstva Sveučilišta u Zagrebu, u akademskoj godini **2026./2027.** Projekt se temelji na zadanoj temi **AutoServis**, autorice Ede Jovičić.

> **Stanje 31. 12. 2026.** [Revizija `3b93976`](https://github.com/ZG-Customs/ZG-Customs/commit/3b93976404f466d6a93e780e10ec3dd4a88645e2) podržava javni katalog, vanjsku prijavu, odobravanje autoservisa i članstva, evidenciju vozila te uređivanje profila. Vlasnik može deaktivirati svoj račun. Backend sadrži red za slanje obavijesti preko Resenda. Rezervacije, radni nalozi i naplata još nemaju cjelovit tijek u ovoj reviziji.

## Opis aplikacije

ZG Customs povezuje vlasnike vozila, servisere i voditelje autoservisa kroz zajednički sustav za organizaciju servisiranja. Cilj je na jednom mjestu objediniti termine, tijek radova, odobravanje dodatnih troškova i servisnu povijest vozila. Vlasnicima vozila namijenjeno je besplatno korištenje, dok zadatak predviđa mjesečnu pretplatu autoservisa za napredne funkcionalnosti.

### Korisničke uloge

| Uloga u aplikaciji | Ciljani opseg po ulozi |
| --- | --- |
| **Vlasnik vozila** | Evidencija vlastitih vozila, zahtjev za termin, praćenje statusa, prihvaćanje ili odbijanje dodatnih radova, pregled računa i povijesti, preuzimanje potvrde te ocjenjivanje servisa. |
| **Serviser** | Profil sa specijalizacijom i pripadnošću autoservisu, pregled dodijeljenih zahtjeva, evidencija radova, dijelova, vremena i napomena, izrada dodatnih ponuda te unos konačnog troška. |
| **Voditelj autoservisa** | Upravljanje serviserima i rasporedom, dodjela zahtjeva, pregled servisne povijesti unutar vlastitog autoservisa i statistike poslovanja. |
| **Administrator platforme** | Upravljanje korisnicima i autoservisima, deaktivacija korisničkih računa, određivanje cijene pretplate i pregled osnovnih podataka o korištenju platforme. |

### Funkcionalni zahtjevi projekta

- **Prijava i korisnički profili:** autentifikacija putem vanjskog pružatelja identiteta uz OpenID Connect / OAuth 2.0, uz unos kontaktnih podataka i podataka o autoservisu prema ulozi.
- **Vozila i termini:** unos registarske oznake, marke, modela, godine proizvodnje i kilometraže te slanje zahtjeva za odabranu vrstu servisa i željeni termin.
- **Praćenje servisiranja:** prikaz statusa zahtjeva i slanje e-mail obavijesti o promjenama putem vanjske usluge.
- **Radovi i ponude:** evidencija izvršenih radova i ugrađenih dijelova te slanje ponuda za dodatne radove koje vlasnik može prihvatiti ili odbiti.
- **Povijest i dokumenti:** pregled obavljenih servisa i detaljnog računa, preuzimanje potvrde o servisu te ostavljanje ocjene i komentara nakon završetka.
- **Organizacija autoservisa:** raspored termina, dodjela servisera i pregled broja servisa prema vrsti, prosječnog trajanja te ukupne vrijednosti usluga.
- **Pretplate i administracija:** mjesečna pretplata autoservisa plaćena kreditnom karticom te upravljanje platformom kroz administratorsku ulogu.

Predviđeni statusi servisnog zahtjeva su: **zatražen**, **potvrđen**, **vozilo zaprimljeno**, **servis u tijeku**, **čeka odobrenje**, **završen** i **otkazan**. Prijelaze opisuje [model ponašanja](docs/4-Arhitektura-i-oblikovanje.md).

[Projektna dokumentacija](docs/Home.md) povezuje zahtjeve, obrasce uporabe, implementirane API rute i rezultate ispitivanja.

<a id="deployment"></a>

## Postavljanje (deployment)

**Radno vrijeme javne aplikacije je svaki dan od 17 do 22 sata po zagrebačkom vremenu.** Azure u 17 sati pokreće virtualni stroj. Spremnicima treba vremena za pokretanje. Za laboratorijske vježbe i obranu održavatelj može [produljiti rad](docs/deployment.md#raspored-vm).

| Podatak | Trenutačno stanje |
| --- | --- |
| Domena | [zgcustoms.duckdns.org](https://zgcustoms.duckdns.org) |
| Platforma za hosting | Microsoft Azure, Ubuntu 24.04 LTS i Docker Compose. |
| Pristup demonstraciji | Katalog je javan. Za evidenciju vozila prijavite se kao vlasnik preko vanjskog pružatelja identiteta. |
| Ograničenja demonstracije | Primjeri servisa i ponuda u pregledu vlasnika koriste ogledne podatke. Popis vozila i profil dohvaćaju se iz baze. |

**Demonstracija.** Prijavite se kao vlasnik. U izborniku **Moj račun → Osobni podaci** uredite kontakt, spremite ga i provjerite nakon osvježavanja. Dodajte ogledno vozilo pa ga arhivirajte i provjerite aktivni popis.

Detalji infrastrukture, konfiguracije i objave opisani su u [vodiču za postavljanje, instalaciju i konfiguraciju](docs/6-Postavljanje-instalacija-i-konfiguracija.md).

<a id="quick-start"></a>

## Brzi početak / instalacija

Repozitorij se može preuzeti preko SSH-a, uz Git i SSH ključ povezan s vlastitim GitHub računom:

```bash
git clone git@github.com:ZG-Customs/ZG-Customs.git
cd ZG-Customs
```

Za pokretanje trebaju Docker s Composeom te Bash i OpenSSL za [pripremu lokalne konfiguracije](scripts/Readme.md). Pri prvom pokretanju iz korijena projekta izvršite sljedeće naredbe.

```bash
bash scripts/init-env.sh
docker compose up -d --build --wait
```

Frontend: `http://localhost:8088`. API: `http://localhost:8080/api/service-types`. Provjera spremnosti: `http://localhost:8080/actuator/health/readiness`.

Za sljedeća pokretanja preskočite inicijalizaciju postojeće `.env`. Katalog radi bez vanjskih usluga. Za rad s korisničkim računima slijedite [upute za OIDC](docs/oidc.md).

[Upute za lokalni razvoj, Windows, SSH tunel, bazu i Azure postavljanje](docs/deployment.md) opisuju konfiguraciju, migracije, testiranje i nadogradnje. Za Java razvoj izvan containera koristi se Java 21 i uključeni Maven Wrapper. [React, Vite i javna domena](docs/frontend.md) opisuje frontend razvoj uz Node.js 24 i razliku između razvojnog poslužitelja i objave aplikacije.

U repozitorij se ne pohranjuju lozinke, privatni SSH ključevi ni pristupni tokeni. Upute za konfiguraciju trebaju sadržavati nazive potrebnih varijabli i ogledne vrijednosti.

Za održavanje pogledajte [provjeru čiste instalacije u CI-ju](docs/deployment.md#provjera-instalacije), [postavke integracija](docs/integrations.md), [probnu obnovu baze](docs/deployment.md#probna-obnova-na-lokalnom-računalu) i [dijagnostiku](docs/deployment.md#dijagnostika).

## Tehnologije

Aplikacija koristi React, TypeScript, Vite, Javu 21, Spring Boot 4.1.2, PostgreSQL 18.6, Caddy i Docker Compose na Ubuntu virtualnom stroju u Azureu.

| Tehnologija ili alat | Uloga u projektu | Razlog odabira |
| --- | --- | --- |
| **Java / Spring Boot** | Poslužiteljski dio, poslovna pravila i API aplikacije. | Većina tima najbolje poznaje Javu; prikladna je za objektno oblikovanje domene vozila, servisnih zahtjeva i ponuda. |
| **React / TypeScript** | Korisničko sučelje za vlasnike vozila, zaposlenike autoservisa i administratora. | Omogućuje organizaciju obrazaca, popisa i prikaza statusa kroz ponovno uporabive komponente. |
| **PostgreSQL** | Pohrana korisnika, vozila, autoservisa, zahtjeva i servisne povijesti. | Domenski podaci imaju jasne odnose i zahtijevaju dosljednost povezanih zapisa. |
| **Docker / Docker Compose** | Ujednačeno pokretanje aplikacije i baze podataka. | Olakšava usklađivanje razvojnog okruženja članova tima i poslužitelja. |
| **Microsoft Azure / Ubuntu** | Javno postavljanje aplikacije. | Tim upravlja rasporedom rada VM-a, konfiguracijom i objavama. |
| **GitHub Actions** | Automatizirani testovi i izgradnja aplikacije. | Provjerava backend na stvarnoj testnoj bazi, gradi frontend i backend te provjerava cijelu aplikaciju kroz Caddy. Server zasebno postavlja odobreni `main` nakon uspješnog CI-ja. |

### Vanjske integracije

- [OpenID Connect](docs/oidc.md) omogućuje vanjsku prijavu nakon konfiguracije pružatelja.
- [Resend](docs/notifications.md) ima predloške i pozadinsku obradu poruka. Slanje je zadano isključeno.
- Stripe je u [PR-u #102](https://github.com/ZG-Customs/ZG-Customs/pull/102), izvan navedene revizije `main` grane.

<a id="team-members"></a>

## Članovi tima

Tim **ZG Customs** ima **6 članova**. U tablici se navodi primarni fokus rada, no svi članovi sudjeluju u razvoju, ispitivanju i dokumentiranju aplikacije.

| # | Ime i prezime | GitHub | Glavna uloga ili doprinos |
| --- | --- | --- | --- |
| 1 | Rino Bago | [@rinobagoFER](https://github.com/rinobagoFER) | Voditelj tima + full stack developer |
| 2 | Ivan Bartol | [@ivanbartol](https://github.com/ivanbartol) i [@slanacexe](https://github.com/slanacexe) | DevOps, Git, CI/CD, postavljanje aplikacije + full stack pripomoć |
| 3 | Jagor Jureković | [@jj56894](https://github.com/jj56894) | Full stack developer + vanjske integracije i pretplate |
| 4 | Potjeh Jureković | [@potjehjurekovic1](https://github.com/potjehjurekovic1) | Backend developer za servisne zahtjeve i poslovne procese autoservisa |
| 5 | Marijan Smiljanić | [@msmilj](https://github.com/msmilj) | Frontend developer za sučelje autoservisa i zaposlenika |
| 6 | Juraj Sviličić | [@sleepless-jura](https://github.com/sleepless-jura) | Frontend developer za sučelje vlasnika vozila |

**Voditelj tima: Rino Bago**

Uloge se mogu mijenjati tijekom projekta. Stvarni doprinosi prate se kroz zadatke, povijest promjena i [pregled aktivnosti grupe](docs/A-Pregled-aktivnosti-grupe.md).

## Doprinos projektu

Promjene se razvijaju u granama oblika `<vrsta>/<oznaka-člana>-<zadatak>`, primjerice `docs/ivanbartol-deployment-update`. Oznaka člana ostaje ista i pri promjeni GitHub računa. Nakon commita i pusha radne grane otvara se pull request (PR) prema `main`.

- **Approval (odobrenje)** potvrđuje da je netko pregledao promjene i prihvaća ih. Potrebno je jedno odobrenje drugog člana s ovlasti Write/Admin; autor ne može odobriti vlastiti PR.
- **Merge (spajanje)** uključuje odobrene promjene u `main`. Nakon ispunjenih uvjeta pregleda mogu ga napraviti samo administratori, trenutačno voditelj `@rinobagoFER` te `@slanacexe` (Ivan Bartol).

Izravni push u `main` nije dopušten. Nove izmjene nakon odobrenja zahtijevaju ponovni pregled. Uz promjenu funkcionalnosti ažuriraju se pripadajuća dokumentacija i testovi.

[GitHub Issues](https://github.com/ZG-Customs/ZG-Customs/issues) služi za praćenje zadataka. [Pregled aktivnosti](docs/A-Pregled-aktivnosti-grupe.md) sadrži plan rada i poveznice na zapisnike.

Projektna dokumentacija održava se u direktoriju [`docs/`](docs/), a [PDF dokumentacije prvog ciklusa](docs/deliverables/PROINZ26_G04.4_ZGC_v1.pdf) nalazi se u `docs/deliverables/`.

<a id="license"></a>

## Licenca

Licenca aplikacije ZG Customs još nije odabrana.

Postojeća datoteka [`LICENSE`](LICENSE) odnosi se na dokumentacijski predložak kolegija autora Vlade Sruka, pod licencom **Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International (CC BY-NC-SA 4.0)**. Ona ne određuje automatski licencu studentske aplikacije.

Kod trećih strana, slike, ikone i drugi uključeni sadržaji zadržavaju vlastite licence i uvjete uporabe.

<a id="ai-usage"></a>

## Uporaba umjetne inteligencije

Pri radu na projektu primjenjuju se FER-ova [pravila o primjerenoj uporabi umjetne inteligencije](https://www.fer.unizg.hr/_download/repository/Policy%20on%20the%20appropriate%20use%20of%20artificial%20intelligence%20at%20the%20faculty%20of%20electrical%20engineering%20and%20computing%5B1%5D.pdf).

**Dosadašnja uporaba:** OpenAI Codex korišten je kao pomoć pri razradi početnog plana, izradi README-a te pripremi početne privremene React stranice, migracije baze, testova, Docker/Caddy konfiguracije i skripti za Azure postavljanje. Codex/Claude Code korišten je i pri usklađivanju dokumentacije.

Svaki član tima osobno pregledava sav kod koji je uz pomoć AI-ja napisao ili izmijenio u dijelu projekta na kojem radi. Prije prihvaćanja promjene pregledava i rezultate provjera. Najviše takvih pregleda obavljaju voditelj tima Rino Bago te Ivan Bartol.

Tim prije objave treba provjeriti točnost opisa i usklađenost sa stvarnim stanjem projekta. Daljnja uporaba alata i provjera rezultata bilježit će se u [projektnoj dokumentaciji](docs/Home.md#izjava-o-uporabi-umjetne-inteligencije).

<a id="code-of-conduct-and-support"></a>

## Kodeks ponašanja i podrška

Od članova tima očekuju se konstruktivna komunikacija, odgovorno izvršavanje dogovorenih obveza te pridržavanje Kodeksa ponašanja studenata FER-a i [Etičkog kodeksa IEEE-a](https://www.ieee.org/about/corporate/governance/p7-8.html).

Repozitorij sadrži [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md), koji treba dopuniti kontaktom za prijavu problema.

Za pitanja o projektu koristite [GitHub Issues](https://github.com/ZG-Customs/ZG-Customs/issues). Ne objavljujte privatne podatke, ključeve ni kopije baze.

---

README je prilagođen predlošku kolegija Programsko inženjerstvo FER-a autora [Vlade Sruka](https://www.fer.unizg.hr/vlado.sruk), licenciranom pod [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/). Opis planirane aplikacije temelji se na zadatku *AutoServis*, Eda Jovičić, listopad 2026. Aplikaciju razvija studentski tim **ZG Customs**.
