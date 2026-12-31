# Razvojno okruženje i Azure server

React i Caddy, Spring Boot i PostgreSQL rade u tri spremnika na jednoj Azure VM. [Prijava](oidc.md) i [Resend](notifications.md) konfiguriraju se odvojeno. Za lokalni pregled kataloga nisu potrebni vanjski računi. Stripe nije dio revizije `3b93976`.

<a id="raspored-vm"></a>

## Radno vrijeme i iznimke za demonstracije

U grupi resursa `rg-zg-customs` otvorite **Logic Apps → zg-customs-daily**. U **Run history** vidi se izvršavanje rasporeda. Za potvrdu stvarnog pokretanja ili oslobađanja resursa otvorite **zg-customs-vm → Activity log**. Stanje nakon gašenja treba biti **Stopped (deallocated)**.

| Vrijeme u Zagrebu | Radnja |
| --- | --- |
| 17:00 | Azure pokreće `zg-customs-vm`. Pričekajte da se spremnici pokrenu pa provjerite [katalog](https://zgcustoms.duckdns.org/api/service-types). |
| 22:00 | Automatizacija čita oznaku `KeepOnUntil` na VM-u. Ako je nema ili je njezin datum danas ili ranije, poziva `deallocate`. |

Za neprekinuti rad od 13. do 15. siječnja 2027. na prvi dan prije 22 sata otvorite **Virtual machines → zg-customs-vm → Tags**, upišite `KeepOnUntil` s vrijednošću `2027-01-15` i spremite promjenu. Provjerite format `YYYY-MM-DD`. Oznaka djeluje odmah i preskače gašenja 13. i 14. siječnja. Ako VM trebate prije 17 sati, ručno odaberite **Start**. Sam unos oznake ne pokreće VM.

Dana 15. siječnja u 22 sata server se gasi po redovnom rasporedu. Za raniji povratak uklonite oznaku prije željenog gašenja. Izvan vremena rada nedostupni su i SSH, sinkronizacija objava te poslovi na VM-u. GitHub Actions radi neovisno o VM-u.

## Lokalno pokretanje

Potrebni su Git, Bash, OpenSSL, Docker s Composeom i, za razvoj izvan containera, Java 21. Maven je uključen kroz Maven Wrapper (`backend/mvnw`, na Windowsu `backend/mvnw.cmd`).

Sljedeće naredbe pokrenite u novom direktoriju. Ako već imate lokalnu kopiju projekta i `.env`, krenite od naredbe `docker compose`.

```bash
git clone https://github.com/ZG-Customs/ZG-Customs.git
cd ZG-Customs
bash scripts/init-env.sh
docker compose up -d --build --wait
curl http://localhost:8080/api/service-types
curl http://localhost:8080/actuator/health/readiness
```

Na Windowsu se skripta može pokrenuti kroz Git Bash. Alternativno kopirajte `.env.example` u `.env` i postavite vlastite lozinke. Primjerne vrijednosti nisu namijenjene serveru. Docker Desktop mora koristiti Linux containere.

Lokalni frontend otvara se na `http://localhost:8088`. PostgreSQL sluša samo na `127.0.0.1:5432`, backend na `127.0.0.1:8080`. Portovi se po potrebi mijenjaju kroz `WEB_HTTP_PORT`, `DB_PORT` i `API_PORT` u `.env`. Backend unutar Docker mreže pristupa bazi preko naziva `postgres`, a ne preko `localhost`.

Za lokalni rad na Javi pokrenite samo `docker compose up -d postgres`, unesite `DB_PASSWORD` iz svoje `.env` u konfiguraciju pokretanja IDE-a i pokrenite `ZgCustomsApplication`. JDBC URL je `jdbc:postgresql://localhost:5432/zg_customs`, korisnik `zg_customs`. Nemojte pokretati lokalni Java proces i backend container na istom portu.

<a id="provjera-instalacije"></a>

## Provjera čiste instalacije

Otvaranje ili ažuriranje PR-a prema `main` pokreće [CI](../.github/workflows/ci.yml). U provjeri **Application tests and Docker builds** otvorite korak **Verify clean installation, migrations and restore**. Sam push na radnu granu bez PR-a ne pokreće taj workflow.

[Skripta](../tests/deployment/verify-installation.sh) na svježem GitHub runneru poziva isti `init-env.sh` i `docker compose up -d --build --wait` kao u README-u. Koristi privremenu datoteku konfiguracije, nasumičan naziv projekta i oznake slika te portove 55433, 18080, 18088 i 18443 kako bi izbjegla sukob s testnom bazom i lokalnim zadanim portovima.

| Provjera | Uvjet prolaza |
| --- | --- |
| Baza i backend | PostgreSQL prihvaća vezu, readiness vraća `UP`, a katalog sadrži četiri vrste servisa. |
| Caddy | [HTTP test](../tests/deployment/smoke_web.py) dohvaća HTML, izgrađeni JavaScript i katalog kroz proxy. `/actuator/health` vraća 404. |
| Flyway | Popis uspješnih verzioniranih migracija u bazi odgovara datotekama ove revizije. |
| Oporavak | `pg_dump` i `pg_restore` završe bez greške. Redci kataloga u zasebnoj bazi `restore_check` jednaki su izvornima. |

Pri izlasku skripta uklanja testne spremnike, mrežu, volumene, svoje oznake slika i privremene datoteke. Za ručno ponavljanje koristite zasebnu lokalnu kopiju repozitorija, lokalni Docker s Composeom (aktivni kontekst s Unix utičnicom), Bash, OpenSSL, Python 3 i slobodne navedene portove. Iz korijena pokrenite `bash tests/deployment/verify-installation.sh`. Taj test ne zahtijeva pristup Azureu ili stvarne ključeve. Ne pokriva javni TLS, stvarnu dostavu poruka ni provjeru produkcijskih podataka.

Nakon izvođenja u zapis provjere unesite poveznicu na CI, SHA testirane revizije, datum i rezultat. Uspjeh ranijeg workflowa ne potvrđuje prolaz ovog novog koraka.

## Baza i migracije

- Podaci ostaju u Docker volumeu `zg-customs_postgres_data` i nakon ponovnog stvaranja containera.
- PostgreSQL slika inicijalizira administratorski račun `postgres`, a `init-app-user.sh` stvara aplikacijski račun `zg_customs` bez superuser ovlasti. Aplikacijski račun vlasnik je aplikacijske baze i može provoditi migracije.
- Flyway pri pokretanju primjenjuje SQL datoteke iz `backend/src/main/resources/db/migration`. Hibernate samo provjerava shemu (`validate`).
- V1 stvara katalog, V2 račune, autoservise, vozila i rezervacije, a V3 red e-pošte. Za novu promjenu odaberite sljedeći slobodan broj u [direktoriju migracija](../backend/src/main/resources/db/migration). Već primijenjene migracije ostavite neizmijenjene.
- Promjena lozinke u `.env` ne mijenja postojeću lozinku u bazi. Postojeće račune treba zasebno ažurirati; nemojte brisati volume radi promjene lozinke.
- `docker compose down` zaustavlja aplikaciju i zadržava volume. **`docker compose down -v` briše bazu** i ne koristi se na zajedničkom serveru.

## SSH pristup s Maca ili Windowsa

Svaki član koristi vlastiti SSH ključ i račun kad mu se odobri pristup. Privatni ključevi se ne dijele. Priprema osobnih računa i dodavanje ključeva opisani su u [uputama za pristup članova tima](team-access.md). Za početni administratorski račun primjer veze je:

```bash
ssh -i ~/.ssh/id_ed25519_ivanbartol ivanbartol@zgcustoms.duckdns.org
```

Azure mrežno pravilo mora dopuštati SSH vezu. Ako je pristup ograničen na određene javne IP adrese, nakon promjene mreže treba ažurirati dopuštene adrese. Za javnu aplikaciju koriste se HTTP/HTTPS portovi Caddyja; port baze i izravni backend ostaju dostupni samo lokalno ili tunelom.

Linux račun `ivanbartol` i naziv njegova SSH ključa ne ovise o trenutačnom GitHub računu. Promjena GitHub računa ne zahtijeva preimenovanje server računa, putanja ili cron poslova. Ostali članovi u naredbama koriste vlastiti Linux račun i ključ.

Za pristup API-ju i bazi pokrenite na vlastitom računalu i ostavite Terminal otvoren:

```bash
ssh -N -i ~/.ssh/id_ed25519_ivanbartol \
  -L 18080:127.0.0.1:8080 -L 15432:127.0.0.1:5432 \
  ivanbartol@zgcustoms.duckdns.org
```

Na Windows PowerShellu napišite tu naredbu u jednom retku. API je zatim dostupan na `http://localhost:18080/api/service-types`, a DBeaver se povezuje na `localhost:15432`, bazu `zg_customs` i osobni PostgreSQL račun koji administrator zasebno dodjeljuje. SSH račun sam po sebi ne daje prijavu u bazu; aplikacijska lozinka ostaje privatna na serveru. DBeaver ima i ugrađenu SSH tunnel opciju, pa zaseban terminalski tunel tada nije potreban.

## Raspored datoteka na serveru

```text
~/apps/zg-customs/
  .env                 # privatne lozinke, ovlasti 600; izvan Gita
  repo/                # kopija javnog GitHub repozitorija
  bin/                 # instalirane deploy/backup/sync skripte
  releases/<git-sha>/   # točno određena verzija izvornog koda
  state/current-sha    # posljednje uspješno postavljena verzija
  state/failed-sha     # neuspjela verzija, ako postoji
  backups/             # lokalne kopije baze
  logs/                # zapisi automatizacije
```

Server ne treba privatni GitHub ključ ni GitHub token za čitanje ovog javnog repozitorija. Privatni ključ s osobnog računala ne kopira se na server.

## Provjere i postavljanje iz GitHuba

1. Promjene se šalju na radnu granu i otvara se PR prema `main`.
2. GitHub Actions workflow **CI** pokreće integracijske testove na zasebnom PostgreSQL-u, provjerava skripte i Compose te gradi Docker imageove backenda i React/Caddy frontenda. Zatim pokreće sva tri containera sa svježom bazom i provjerava API, naslovnicu, JavaScript datoteku i blokiranje javnog pristupa management endpointovima.
3. Nakon pregleda i spajanja PR-a, CI se ponovno izvršava za točan commit na `main`.
4. Dok radi, server svakih pet minuta provjerava `main`. Postavlja samo commit s uspješno dovršenim CI workflowom iz ovog repozitorija, događaja `push`, za tu istu verziju koda.
5. Server gradi oba aplikacijska imagea označena punim Git SHA-om, prije nadogradnje stvara kopiju postojeće baze i čeka da PostgreSQL, backend i web budu zdravi. Nakon dodatne provjere spremnosti backenda i weba zapisuje `current-sha`.

Ovo je postavljanje koje pokreće server: GitHub runner ne treba ulazni SSH pristup serveru. Kod se gradi na serveru; GHCR se u ovoj početnoj konfiguraciji ne koristi. Objava nije trenutačna: nakon mergea treba pričekati završetak CI-ja, sljedeću provjeru servera i izgradnju. Automatizacija trenutačno postavlja svaki novi uspješno provjereni commit na `main`, uključujući promjene samo u dokumentaciji. Pri zamjeni containera moguć je kratak prekid rada.

Brisanje radne grane ne mijenja objavljenu inačicu. Za novu funkcionalnost potreban je pregled i merge u `main`; lokalna izmjena ili push samo u radnu granu ne objavljuju se automatski.

Primjer početne instalacije automatizacije, nakon provjere skripti:

```bash
mkdir -p "$HOME/apps/zg-customs"/{bin,state,logs,backups,releases}
git clone https://github.com/ZG-Customs/ZG-Customs.git "$HOME/apps/zg-customs/repo"
cd "$HOME/apps/zg-customs/repo"
bash scripts/init-env.sh "$HOME/apps/zg-customs/.env"
cp ops/deploy.sh ops/backup.sh ops/sync.py ops/retain_images.py ops/prepare-team-accounts.sh "$HOME/apps/zg-customs/bin/"
```

Na **novom serveru**, prije prvog postavljanja uredite privatnu `.env` prema [konfiguraciji domene i HTTPS-a](frontend.md#azure-i-duckdns), usmjerite DNS i dopustite TCP portove 80 i 443. Početnu pregledanu inačicu postavite iz serverove mape `repo/` naredbom `bash "$HOME/apps/zg-customs/bin/deploy.sh" "$(git rev-parse HEAD)"`. Ovi koraci početne instalacije već su provedeni na postojećem serveru.

Na serveru je vremenska zona UTC. U osobnom rasporedu (`crontab -e`) zadržite ostale poslove i provjerite da za svaku skriptu postoji samo jedan unos.

```cron
*/5 * * * * /usr/bin/python3 /home/ivanbartol/apps/zg-customs/bin/sync.py >> /home/ivanbartol/apps/zg-customs/logs/sync.log 2>&1
30 18 * * * /bin/bash /home/ivanbartol/apps/zg-customs/bin/backup.sh >> /home/ivanbartol/apps/zg-customs/logs/backup.log 2>&1
```

Primjer koristi korisnika `ivanbartol`; na drugom serveru promijenite putanje. Dnevna kopija u 18:30 UTC odgovara 19:30 zimi i 20:30 ljeti u Zagrebu. Ako je VM tada ugašen, taj se termin propušta. Promjene skripti u `ops/` treba nakon pregleda ponovno kopirati u `bin/`; sama objava novog commita ne zamjenjuje instalirani upravljački kod.

Za ručno pokretanje automatizacije administrator može upotrijebiti `python3 ~/apps/zg-customs/bin/sync.py`; ta naredba može pokrenuti stvarno postavljanje, pa nije samo provjera stanja. Za čitanje trenutačne verzije koristite `cat ~/apps/zg-customs/state/current-sha`. Neuspjeh GitHub API-ja ili nedovršen CI odgađaju postavljanje. Neuspjelo postavljanje označava se u `state/failed-sha`; automatizacija neće beskonačno ponavljati isti neuspjeli commit. Nakon otklanjanja uzroka pokrenite `deploy.sh` s punim SHA-om ili objavite ispravak kroz novi PR.

## Upravljanje i sigurnosne kopije

```bash
root="$HOME/apps/zg-customs"
export APP_VERSION="$(cat "$root/state/current-sha")"
docker compose --project-name zg-customs --env-file "$root/.env" \
  -f "$root/releases/$APP_VERSION/compose.yaml" ps
docker compose --project-name zg-customs --env-file "$root/.env" \
  -f "$root/releases/$APP_VERSION/compose.yaml" logs --tail=100 backend
bash "$root/bin/backup.sh"
```

Prije nadogradnje postojeće baze i u dnevnom terminu [skripta](../ops/backup.sh) pokreće `pg_dump` u spremniku `postgres`. Rezultat prvo zapisuje kao `.dump.tmp`. Nakon uspjeha i provjere veličine preimenuje ga u `backups/<UTC>-<prvih 12 znakova SHA>.dump`. Usporedite zapis u `logs/backup.log` s vremenom i veličinom dovršene datoteke. Provjera čitljivosti zahtijeva zasebnu obnovu.

Redovite kopije ostaju na istom serveru. [Probna obnova od 28. 12.](5-Ispitivanje.md#provjere-nakon-m1) koristila je ručno prenesenu kopiju. Redoviti vanjski prijenos i rok čuvanja ostaju otvoreni. Kopije i zapise s osobnim podacima držite izvan repozitorija.

### Prijenos s VM-a i provjera integriteta

U administratorskoj SSH sesiji pokrenite `bash "$HOME/apps/zg-customs/bin/backup.sh"` ako trebate novu kopiju. Uspjeh potvrđuje redak `Database backup created`. Ručno pokretanje piše u terminal, a cron u `logs/backup.log`. Odaberite točan naziv dovršene kopije i na VM-u izračunajte SHA-256 naredbom `sha256sum "$HOME/apps/zg-customs/backups/NAZIV.dump"` uz zamjenu naziva.

Na Macu u Bashu koristite odobreni SSH pristup i provjereni ključ poslužitelja. Zamijenite naziv, adresu i putanju ključa prema [uputama za SSH](#ssh-pristup-s-maca-ili-windowsa). Za svako preuzimanje napravite zaseban privatni direktorij izvan repozitorija.

```bash
umask 077
backup_dir="$(mktemp -d "$HOME/zg-backup.XXXXXXXX")" &&
file='NAZIV.dump' &&
scp -i "$HOME/.ssh/id_ed25519_ivanbartol" \
  "ivanbartol@zgcustoms.duckdns.org:apps/zg-customs/backups/$file" "$backup_dir/" &&
  shasum -a 256 "$backup_dir/$file"
```

Ako preuzimanje ne uspije ili se svih 64 znaka ne podudaraju s izvornim zbrojem, prekinite postupak. Sačuvajte izvornu kopiju. Podudaranje potvrđuje prijenos, a ispravnost sadržaja provjerava se obnovom.

### Probna obnova na lokalnom računalu

Koristite pouzdanu kopiju i lokalni Docker s preuzetom slikom `postgres:18.6-bookworm`. U istoj Bash sesiji pokrenite blok u nastavku. Privremeni PostgreSQL nema mrežni pristup ni objavljene portove. Ne pokreće se backend pa obnovljene poruke ne odlaze primateljima.

```bash
(
  set -euo pipefail
  test -s "$backup_dir/$file"
  db="$(docker run --rm -d --network none \
    -e POSTGRES_PASSWORD="$(openssl rand -hex 32)" postgres:18.6-bookworm)"
  trap 'docker stop "$db" >/dev/null' EXIT
  for i in {1..60}; do
    if docker exec "$db" pg_isready -h 127.0.0.1 -U postgres >/dev/null; then break; fi
    sleep 1
  done
  docker exec "$db" pg_isready -h 127.0.0.1 -U postgres
  docker exec "$db" createdb -U postgres -T template0 restore_check
  docker exec -i "$db" pg_restore -U postgres -d restore_check \
    --exit-on-error --no-owner --no-privileges < "$backup_dir/$file"
  docker exec -i "$db" psql -X -U postgres -d restore_check -v ON_ERROR_STOP=1 <<'SQL'
SELECT version, success FROM flyway_schema_history ORDER BY installed_rank;
SELECT count(*) AS vrste_servisa FROM service_types;
SELECT count(*) AS korisnici FROM users;
SELECT count(*) AS vozila FROM vehicles;
SELECT count(*) AS rezervacije FROM bookings;
SELECT count(*) AS vozila_bez_vlasnika
FROM vehicles v LEFT JOIN users u ON u.id = v.owner_id WHERE u.id IS NULL;
SELECT count(*) AS rezervacije_bez_vozila
FROM bookings b LEFT JOIN vehicles v ON v.id = b.vehicle_id WHERE v.id IS NULL;
SQL
)
```

Provjerite da je obnova završila bez greške, da su očekivane migracije uspješne i da oba posljednja upita vraćaju nulu. Usporedite broj zapisa s referentnim stanjem iz vremena kopiranja. Za provjeru veza koristite testne podatke s poznatim vlasnikom, vozilom i rezervacijom. Prazne tablice ne dokazuju očuvanje veza. Zabilježite datum, SHA, verzije migracija i rezultat bez osobnih podataka. Privremena baza uklanja se po izlasku iz bloka, a preuzeta kopija ostaje u privatnom direktoriju.

### Ako objava ne uspije

1. Provjerite `logs/sync.log`, `state/current-sha` i, ako postoji, `state/failed-sha`. Prva oznaka opisuje posljednju uspješnu objavu. Provjerite i stvarne oznake pokrenutih spremnika jer neuspjeh može uslijediti nakon zamjene dijela sustava.
2. Prije zahvata sačuvajte novu kopiju ako je baza dostupna i usporedite primijenjene migracije s ciljnim izdanjem. Ne brišite podatkovni volumen i ne mijenjajte Flyway povijest ručno.
3. Za pogrešku konfiguracije vratite provjerene postavke. Za pogrešku koda pripremite ispravak ili povrat kroz pregledani PR i uspješan CI. Za ponovni pokušaj iste revizije nakon otklanjanja uzroka održavatelj može pokrenuti `deploy.sh` s njezinim punim SHA-om.
4. Vraćanje aplikacijske slike ne poništava migracije. Ako se shema promijenila, prije povratka potvrdite kompatibilnost. Obnova na aktivnom sustavu zahtijeva zasebnu odluku tima, zaustavljanje pisanja, potvrđenu kopiju i plan prijenosa vlasništva i ovlasti. Probna obnova iznad preskače vlasnike i ovlasti.
5. Provjerite spremnost backenda, javni katalog i zapis `state/current-sha` nakon oporavka.

### Zadržavanje Docker slika

Nakon uspješne objave [skripta za čišćenje slika](../ops/retain_images.py) zadržava backend i web sliku za aktivno i dva prethodna različita uspješna izdanja. Redoslijed pamti u `state/image-retention`. Dok nema tri zabilježena izdanja ne uklanja slike. Uklanja samo stare oznake projekta s punim Git SHA-om i preskače slike koje koristi bilo koji container, uključujući zaustavljene. Pogreška održavanja zapisuje se u deploy log. Na ovom namjenskom VM-u Buildx uklanja višak neiskorištenog cachea zadanog buildera s ciljem od 2 GB. Kopije baze, PostgreSQL i Docker volumei ostaju izvan tog postupka.

Uz `--apply` valjana povijest atomarno se sprema prije Docker provjera, pa pogreška pri provjeri ili čišćenju ne izostavlja uspješno izdanje iz evidencije. Ako nedostaje neki image zadržanih izdanja, skripta navodi njegov `repo:sha` i prekida čišćenje. Docker provjere i pojedinačna brisanja imaju timeout od 60 sekundi, a čišćenje cachea 300 sekundi; greške navode fazu i egzaktnu naredbu koja nije uspjela. Pokretanje bez `--apply` ne mijenja povijest ni Docker stanje.

Plan čišćenja može se pogledati na serveru bez brisanja:

```bash
zg_root="$HOME/apps/zg-customs"
flock "$zg_root/state/deploy.lock" python3 "$zg_root/bin/retain_images.py"
docker system df
```

Za ručno izvršavanje iste naredbe dodajte `--apply` iza imena skripte. Zajedno instalirajte ažurirani `deploy.sh` i `retain_images.py` u `bin/`. Sačuvane slike omogućuju povratak aplikacijskog koda uz provjeru kompatibilnosti sa shemom baze.

## Testiranje backenda

Integracijski testovi koriste **zasebnu** bazu `zg_customs_test`, ne zajedničku aplikacijsku bazu. Primjer lokalnog testnog containera:

```bash
docker run --rm -d --name zg-customs-test-db \
  -e POSTGRES_DB=zg_customs_test -e POSTGRES_USER=zg_customs_test \
  -e POSTGRES_PASSWORD=test-only-password \
  -p 127.0.0.1:55432:5432 postgres:18.6-bookworm
cd backend
./mvnw -B verify
docker stop zg-customs-test-db
```

Pričekajte da `pg_isready` u testnom containeru potvrdi spremnost prije testova. Testovi provjeravaju čitanje podataka kroz HTTP iz stvarnog PostgreSQL-a, migraciju i jedinstvenost šifre vrste servisa, health odgovor i zabranu neimplementiranih operacija pisanja. Testovi automatizacije pokreću se iz korijena s `python3 -m unittest discover -s tests/deployment -v`.

## Dijagnostika

Lokalne naredbe izvršavajte iz korijena repozitorija. Na VM-u koristite [naredbe za aktivno izdanje](#upravljanje-i-sigurnosne-kopije) s njegovim punim SHA-om, datotekom `compose.yaml` i privatnom konfiguracijom. Prije dijeljenja rezultata uklonite osobne podatke, ključeve i tokene.

| Simptom | Što provjeriti i kako nastaviti |
| --- | --- |
| Docker se ne pokreće | `docker info` treba prikazati poslužitelj, a `docker compose version` verziju dodatka. Ako naredba nedostaje, instalirajte Docker s Composeom. Ako nema veze s poslužiteljem, pokrenite Docker Desktop ili Docker Engine i provjerite `docker context show`. |
| Port je zauzet | Pregledajte `docker ps` i lokalne procese. Za razvoj promijenite odgovarajući `DB_PORT`, `API_PORT`, `WEB_HTTP_PORT` ili `WEB_HTTPS_PORT` u lokalnoj `.env`. Ponovno pokrenite Compose i uskladite adresu u Viteu ili OIDC povratnu adresu. CI traži zasebne slobodne portove navedene u [provjeri instalacije](#provjera-instalacije). |
| Backend nije spreman ili Flyway prijavljuje pogrešku | Pregledajte `docker compose ps -a` i `docker compose logs --tail=100 postgres backend`. Ako prijava u bazu ne prolazi, provjerite odgovaraju li lozinke postojećem volumenu. Kod različitog kontrolnog zbroja utvrdite koja je migracija promijenjena, vratite njezin izvorni sadržaj i izmjenu uvedite novom migracijom. |
| Google prijava je skrivena ili se povratak prekida | Provjerite `/api/auth/provider`, profil `oidc`, izdavatelja, registrirani URL s točnim protokolom, portom i putanjom te `OIDC_SECURE_COOKIE`. Nakon promjene konfiguracije [ponovno primijenite postavke](integrations.md#primjena-promjena). |
| E-pošta ne stiže | Provjerite radi li VM, zatim u bazi pregledajte samo broj poruka po stanju naredbom `SELECT status, count(*) FROM email_notifications GROUP BY status;`. Ako zapisa nema, provjerite poziva li poslovna radnja `enqueue`. Za `PENDING` provjerite radnika i termin pokušaja, za `FAILED` konfiguraciju ključa i pošiljatelja, a za `SENT` dostavu kod pružatelja. |
| Promjena se ne vidi na domeni | Usporedite SHA na `main` s posljednjim uspješnim CI-jem za događaj `push` i `state/current-sha`. Dok VM radi, pričekajte sljedeću petominutnu provjeru i izgradnju. Pregledajte `logs/sync.log` i `state/failed-sha`. |
| Stranica i SSH nisu dostupni | Najprije provjerite [raspored VM-a](#raspored-vm) i Azure Activity log. Ako VM radi, provjerite DNS zapis, mrežna pravila, spremnike i Caddy zapisnike. `KeepOnUntil` samo odgađa gašenje. |

## Vanjske usluge

[Objedinjene upute za integracije](integrations.md) navode obvezne postavke, primjenu promjena i status Stripea u PR-u #102.

Za uključivanje vanjske prijave na poslužitelju postavite OIDC varijable u privatnom `.env` koji učitava deployment skripta. Za `OIDC_PUBLIC_URL` koristite javni HTTPS URL aplikacije i registrirajte pripadajuću callback adresu kod pružatelja. Javni katalog vrsta servisa radi i bez OIDC profila. [Upute za OIDC](oidc.md)

Za [Resend](notifications.md) provjerite zasebnu konfiguraciju i stanje radnika. Dijagnostičke rute backenda dostupne su lokalno ili kroz SSH tunel. Caddy blokira javni pristup tim rutama.

## Provjera javnog postavljanja — 27. 10. 2026.

Ovaj povijesni zapis opisuje tadašnje stanje, uključujući raniji termin kopiranja. Aktualni raspored nalazi se u [uputama za postavljanje](#provjere-i-postavljanje-iz-githuba).

- Aktivna inačica: `a2f9eeb383e40c566f477db2d89f66f668d25080`, jednaka provjerenom `main` i oznakama oba aplikacijska imagea.
- Sva tri containera (`web`, `backend`, `postgres`) imaju status `healthy`; zapis automatizacije potvrđuje uspješno postavljanje te inačice.
- [Javna naslovnica](https://zgcustoms.duckdns.org) i `/api/service-types` odgovaraju preko HTTPS-a; API vraća četiri vrste servisa. HTTP preusmjerava na HTTPS, a javni `/actuator/health` vraća `404`.
- Web koristi javne TCP portove 80/443; baza 5432 i izravni backend 8080 vezani su na `127.0.0.1`.
- Instalirane skripte `deploy.sh`, `backup.sh` i `sync.py` odgovaraju sadržaju u provjerenom `main`.
- Cron provjerava `main` svakih pet minuta i izrađuje kopiju baze u 03:30 UTC. Posljednja zatečena kopija nastala je 27. 10. 2026. u 03:30 UTC; kopije se čuvaju na istom serveru.
- Privatna `.env` ima ovlasti `600`. Osobni Linux računi pet članova postoje bez `sudo` i Docker grupa. Osobni PostgreSQL računi još nisu dodijeljeni; postoje prijavni računi `postgres` i `zg_customs`.

Pri početnom postavljanju prethodno su provjereni očuvanje probnog zapisa nakon ponovnog stvaranja PostgreSQL containera i obnova sigurnosne kopije u zasebnu testnu bazu. Te provjere nisu ponovno izvođene pri ovom usklađivanju dokumentacije. Ovaj zapis opisuje stanje na navedeni datum; buduće objave prate se kroz `state/current-sha` i zapise automatizacije.

<a id="provjera-m1"></a>

## Javna provjera M1 i rezultati CI-ja od 20. 11. 2026.

- [HTTP provjera](../tests/deployment/smoke_web.py) na [javnoj adresi](https://zgcustoms.duckdns.org) prošla je preko HTTPS-a. Naslovnica je vratila 200, JavaScript paket bio je dostupan, katalog je sadržavao četiri vrste servisa, a javni `/actuator/health` vratio je 404. Na `/api/auth/provider` potvrđena je vrijednost `enabled: true`.
- Na grani `main` za [reviziju df824b4](https://github.com/ZG-Customs/ZG-Customs/commit/df824b47d7d2c602d071623155a6a1bc93e06a06) prošli su [CI](https://github.com/ZG-Customs/ZG-Customs/actions/runs/44817288193) i [generiranje UML dijagrama](https://github.com/ZG-Customs/ZG-Customs/actions/runs/44817288245). CI je izvršio testove nad zasebnim PostgreSQL-om, izgradio spremnike i pokrenuo aplikaciju sa svježom bazom.
- Javna provjera obuhvatila je anonimne zahtjeve. Dovršetak prijave stvarnim računom, točna revizija pokrenutih spremnika i obnova aktualne kopije baze zahtijevaju zasebnu provjeru.
