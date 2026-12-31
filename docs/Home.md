# ZG Customs — Projektna dokumentacija

**Kolegij:** [Programsko inženjerstvo](https://www.fer.unizg.hr/predmet/proinz), Fakultet elektrotehnike i računarstva Sveučilišta u Zagrebu  
**Akademska godina:** 2026./2027.<br>
**Tim:** G04.4 · ZG Customs<br>
**Nastavnik:** Vlado Sruk  
**Asistentica:** Eda Jovičić

## Pregled projekta

ZG Customs povezuje vlasnike vozila, servisere, voditelje autoservisa i administratore. [Opseg projekta](1-Projekt.md) opisuje cilj aplikacije, a [popis API ruta](4-Arhitektura-i-oblikovanje.md#implementirane-api-rute) pokazuje koje radnje podržava backend.

U odnosu na predaju M1 dodani su uređivanje profila, deaktivacija vlasničkog računa, sučelje servisera i podrška za slanje e-pošte. [Pregled implementacije od 31. 12. 2026.](frontend.md#sučelja-po-ulogama) razlikuje radnje povezane s bazom od oglednih prikaza.

**Aplikacija i osnovno postavljanje:** [README repozitorija](../README.md#quick-start)<br>
**Javna aplikacija** · [zgcustoms.duckdns.org](https://zgcustoms.duckdns.org) · [raspored rada 17–22 h](deployment.md#raspored-vm)

## Članovi tima i uloge

Ažurirani popis članova, njihovih GitHub profila i glavnih uloga ili doprinosa nalazi se u [README-u repozitorija](../README.md#team-members).

## Kazalo dokumentacije

| Stranica | Svrha |
| --- | --- |
| [1. Opseg projekta](1-Projekt.md) | Problem, cilj i granice projekta |
| [2. Analiza zahtjeva](2-Analiza-zahtjeva.md) | Zahtjevi, ograničenja i sljedivost |
| [3. Obrasci uporabe](3-Obrasci-uporabe.md) | Akteri i reprezentativne interakcije korisnika |
| [4. Arhitektura i oblikovanje](4-Arhitektura-i-oblikovanje.md) | Glavne odluke oblikovanja, struktura, podaci i ponašanje |
| [5. Ispitivanje](5-Ispitivanje.md) | Pristup ispitivanju, stvarni rezultati i poznati nedostaci |
| [6. Postavljanje, instalacija i konfiguracija](6-Postavljanje-instalacija-i-konfiguracija.md) | Lokalna instalacija, konfiguracija, javno postavljanje i administracija |
| [7. Zaključak i budući rad](7-Zakljucak-i-buduci-rad.md) | Zaključak i moguća daljnja poboljšanja |
| [A. Pregled aktivnosti grupe](A-Pregled-aktivnosti-grupe.md) | Aktivnosti tima, doprinosi i izazovi |

## Ključne točke projekta

| Kontrolna točka | Demonstracija | Video |
| --- | --- | --- |
| Iteracija 1 | [Javna aplikacija](https://zgcustoms.duckdns.org) · [PDF dokumentacije M1](deliverables/PROINZ26_G04.4_ZGC_v1.pdf) | — |
| Završni pregled | [Priprema demonstracije #85](https://github.com/ZG-Customs/ZG-Customs/issues/85) i [završna objava #86](https://github.com/ZG-Customs/ZG-Customs/issues/86) | — |

Dokumentacija se kontinuirano ažurira kako se aplikacija razvija.

## Organizacija projekta i razvojni proces

**Način rada:** Članovi razvijaju promjene na radnim granama i spajaju ih u `main` kroz pull requestove.<br>
**Praćenje trenutačnih zadataka i nedostataka:** [GitHub Issues](https://github.com/ZG-Customs/ZG-Customs/issues).

## Operativne upute

- [Čista instalacija u CI-ju](deployment.md#provjera-instalacije) · [Dijagnostika](deployment.md#dijagnostika) · [Konfiguracija integracija](integrations.md)
- [Razvoj, objava i oporavak baze](deployment.md) · [Pristup serveru](team-access.md)
- [Frontend i domena](frontend.md) · [Vanjska prijava](oidc.md) · [E-mail obavijesti](notifications.md)

## Pravila dokumentacije

Za ažuriranje projektnih dijagrama i preuzimanje generiranih SVG slika pogledajte [Upute za UML dijagrame](puml/Readme.md).

Uz promjenu dijagrama ažurirajte PlantUML izvor i odgovarajući SVG. Za rezultate ispitivanja navedite datum, okruženje i reviziju. PDF prvog ciklusa ostaje zapis predane inačice.

## Akademski integritet, ponašanje i licenciranje

README repozitorija sadrži projektnu [izjavu o uporabi umjetne inteligencije](../README.md#ai-usage), [informacije o kodeksu ponašanja i podršci](../README.md#code-of-conduct-and-support) te [status licence ili ponovne uporabe](../README.md#license). Pristupni podaci i druge tajne nikada se ne objavljuju u dokumentaciji niti dijele u običnim porukama.

## Izjava o uporabi umjetne inteligencije

Sažetak je dostupan u [README-u](../README.md#ai-usage).

### Korišteni alati

| Alat | Inačica ili model | Koristio/la | Glavna svrha |
| --- | --- | --- | --- |
| OpenAI Codex | — | Ivan Bartol | Priprema dokumentacije M1, ER dijagrama i PDF-a za predaju, postavke računa, Azure i ažuriranje vodiča. |

### Opseg doprinosa umjetne inteligencije

| Stranica, datoteka ili artefakt | Vrsta pomoći | Što je alat proizveo | Što je tim zadao i promijenio | Lokacija |
| --- | --- | --- | --- | --- |
| Analiza zahtjeva, revizija 30. 10. 2026. | Preoblikovanje i provjera sljedivosti uz OpenAI Codex | Prijedlog objedinjavanja 28 funkcijskih zahtjeva u 16, razrada kriterija i prioriteta te mapa starih i novih oznaka. | Ivan Bartol zadao je povratnu informaciju asistentice, traženi opseg revizije i očuvanje nastavnih primjera. Pregled tima tek slijedi. | [Analiza zahtjeva](2-Analiza-zahtjeva.md) |
| Predaja M1, 20. 11. 2026. | Priprema PDF-a i ER dijagrama uz OpenAI Codex | Sažetak dokumentacije, prijelom i fizički prikaz baze iz migracija. | Ivan Bartol zadao je opseg predaje i oznaku tima. ER model uspoređen je sa shemom u PostgreSQL-u, a tvrdnje o ispitivanjima sa zapisima CI-ja i javne provjere. | [PDF M1](deliverables/PROINZ26_G04.4_ZGC_v1.pdf) · [Ispitivanje](5-Ispitivanje.md) |
| Postavke računa | Priprema koda i testova | Zajednički obrazac profila i potvrda deaktivacije. | Ivan Bartol zatražio je uređivanje podataka i provjerio ponašanje nakon objave. | [PR #103](https://github.com/ZG-Customs/ZG-Customs/pull/103) |
| Infrastruktura i dokumentacija, prosinac 2026. | Pomoć pri konfiguraciji i provjeri | Raspored VM-a, provjera obnove, ažurirani opisi i dijagrami. | Ivan Bartol odredio je vrijeme rada i zatražio lokalne izmjene na pregled. | [Operativni vodič](deployment.md), [ispitivanje](5-Ispitivanje.md) |

Ovaj popis još nije potpun. Ranija pomoć pri izradi dokumentacije i početne aplikacije navedena je u [sažetku README-a](../README.md#ai-usage); izostanak artefakta iz tablice ne znači da je izrađen bez pomoći umjetne inteligencije.

### Provjera generiranog sadržaja

Za reviziju `3b93976` opisi su uspoređeni s kontrolerima, migracijama, sučeljem i CI konfiguracijom. [Rezultati](5-Ispitivanje.md) razdvajaju stvarna izvođenja od planiranih provjera. Pregled članova tima prije prihvaćanja izmjena ostaje zaseban korak.

### Ispravci i ograničenja

Pri usklađivanju dokumentacije uklonjeni su primjeri za drugi projekt i ispravljen zastarjeli opis kataloga kao jedine implementirane funkcije. Stari termin izrade kopije ostaje u datiranom zapisniku. Za pojedine starije navode nije utvrđeno jesu li potekli od alata ili člana tima.
