# Frontend i javna domena

React, TypeScript i Vite čine web-klijent. Naslovnica učitava katalog preko `GET /api/service-types`. [Raspored VM-a](deployment.md#raspored-vm) određuje kada je dostupna javna aplikacija.

## Sučelja po ulogama

| Uloga | Ulaz i dostupne radnje u reviziji `3b93976` |
| --- | --- |
| Vlasnik | `/login/user` → `/dashboard/owner`. Popis, dodavanje i arhiviranje vozila koriste `/api/vehicles`. Izbornik **Moj račun** otvara uređivanje osobnih podataka i potvrdu deaktivacije. |
| Serviser | `/login/mechanic` → `/dashboard/mechanic`. Profil uključuje specijalizacije i prikaz članstva. |
| Voditelj | `/login/manager`. Prijava autoservisa, uređivanje aktivnog profila i upravljanje članstvima. |
| Administrator | Postojeći administratorski račun preko `/login/user`. Pregled prijava autoservisa, odluke i uređivanje profila. |

[Zajednički obrazac](../frontend/src/auth/ProfileSettings.tsx) koristi [klijent za račune](../frontend/src/auth/accountApi.ts). Za izmjene dohvaća CSRF token i uz podatke šalje ID otvorenog računa.

**Granice demonstracije.** [Vlasnički pregled](../frontend/src/dashboard/owner/OwnerDashboard.tsx) prikazuje ogledne servise i dodatnu ponudu čak i kada korisnik nema vozila. [Klijent servisera](../frontend/src/dashboard/mechanic/mechanicServicesApi.ts) očekuje `/api/services`. Odgovarajući kontroleri za naloge, radove i ponude još nedostaju u toj reviziji.

## Lokalni razvoj

Za razvoj je preporučen Node.js 24 LTS. Iz korijena repozitorija:

```bash
docker compose up -d --build backend
cd frontend
npm ci
npm run dev
```

Prije prvog pokretanja pripremite `.env` prema [uputama za razvoj](deployment.md). Vite ispisuje lokalnu adresu, obično `http://localhost:5173`. Nakon spremanja React/CSS datoteka osvježava prikaz. Pozive na `/api` razvojni poslužitelj prosljeđuje backendu na `127.0.0.1:8080`; cilj se podešava u `vite.config.ts` ako backend koristi drugi port.

```bash
npm run build
npm run preview
```

`build` provjerava TypeScript i stvara optimizirane datoteke u `frontend/dist`. `preview` služi lokalnoj provjeri tih datoteka. Izgrađene datoteke i `node_modules` ne šalju se u Git. U repozitorij se šalju izvorni kod, `package.json` i `package-lock.json`.

## Pokretanje cijele aplikacije

```bash
docker compose up -d --build --wait
```

Lokalni frontend dostupan je na `http://localhost:8088`. Docker tijekom izgradnje koristi Node.js, a konačni `web` container koristi Caddy za posluživanje HTML/CSS/JavaScript datoteka. U korisnikovu pregledniku React prikazuje sučelje. Caddy prosljeđuje `/api/*` backendu; backend pristupa PostgreSQL-u. Preglednik nema izravnu vezu s bazom.

```text
Preglednik → Caddy (React datoteke i HTTPS)
                   └→ /api/* → Spring Boot → PostgreSQL
```

Razvojni Vite poslužitelj ne koristi se za javno posluživanje aplikacije. Za promjenu frontenda izrađuje se novi Docker image, jednako kao za backend. Oba imagea označena su Git commitom i objavljuju se zajedno nakon pregleda PR-a i uspješnog CI-ja na `main`. Dok radi, server provjerava novu inačicu svakih pet minuta, nakon čega slijedi izgradnja i zamjena containera. Frontend developer za taj postupak ne treba SSH pristup serveru.

## Azure i DuckDNS

Javna adresa aplikacije je **[https://zgcustoms.duckdns.org](https://zgcustoms.duckdns.org)**. A zapis domene pokazuje na javnu IP adresu Azure VM-a. Na serveru su u privatnoj `~/apps/zg-customs/.env` postavljene ove vrijednosti; za lokalni razvoj zadržavaju se zadane vrijednosti iz `.env.example`:

```dotenv
SITE_ADDRESS=zgcustoms.duckdns.org
WEB_BIND=0.0.0.0
WEB_HTTP_PORT=80
WEB_HTTPS_PORT=443
```

Za javno postavljanje Azure NSG mora dopuštati dolazni TCP promet na portovima `80` i `443`; za postojeći server to je već omogućeno. Ako je Ubuntu firewall uključen, isto treba dopustiti i ondje. Caddy automatski pribavlja i obnavlja TLS certifikat te HTTP preusmjerava na HTTPS. Certifikati se čuvaju u volumeu `zg-customs_caddy_data`, koji treba očuvati pri nadogradnjama.

PostgreSQL `5432` i izravni backend `8080` ostaju vezani na `127.0.0.1`. Javni Caddy ne prosljeđuje `/actuator` endpointove. Spring Security obrađuje prijavu i CSRF zaštitu. Backend provjerava ulogu i pripadnost podataka za zaštićene radnje.

Ako administrator naknadno promijeni te varijable u serverovoj `.env`, promjene se ne primjenjuju same. Za ponovno stvaranje samo web containera postojeće objavljene inačice koristi se:

```bash
root="$HOME/apps/zg-customs"
export APP_VERSION="$(cat "$root/state/current-sha")"
docker compose --project-name zg-customs --env-file "$root/.env" \
  -f "$root/releases/$APP_VERSION/compose.yaml" \
  up -d --no-deps --no-build --wait web
```

To je administracijska promjena konfiguracije. Za promjene React koda koristi se uobičajeni PR i objava iz `main`.

DuckDNS token nije potreban za ovo postavljanje i ne pohranjuje se u repozitorij. Nakon promjene javne IP adrese treba ažurirati A zapis. [Javna provjera od 20. 11. 2026.](deployment.md#provjera-m1) potvrdila je dostupnost web-aplikacije, kataloga i uključenu vanjsku prijavu.

Izvori: [Vite — lokalni razvoj](https://vite.dev/guide/), [Vite — izgradnja i objava](https://vite.dev/guide/static-deploy.html), [Caddy — automatski HTTPS](https://caddyserver.com/docs/quick-starts/https).
