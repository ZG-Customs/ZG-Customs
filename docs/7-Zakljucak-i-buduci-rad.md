# 7. Zaključak i budući rad

Pregled se odnosi na razvojnu inačicu od 31. 12. 2026. Završna isporuka još je otvorena.

## 7.1 Rezultati projekta

U prvom ciklusu vlasnik može registrirati račun, dodati vozilo, ponovno otvoriti svoj popis i arhivirati vozilo. Voditelj podnosi prijavu autoservisa, administrator o njoj odlučuje, a serviser može zatražiti članstvo. [Rezultati od 20. 11. 2026.](5-Ispitivanje.md) obuhvaćaju ispitne identitete, vlasničke ovlasti i dostupnost javne aplikacije.

Nakon M1 sve aktivne uloge dobile su mogućnost uređivanja profila, a vlasnik može deaktivirati svoj račun. Sučelje servisera uključuje obrasce za radove i ponude. Za rad s pravim nalozima još treba povezati te obrasce s poslužiteljskim rutama. Backend ima red poruka i podršku za Resend.

## 7.2 Izazovi i naučene lekcije

Brisanje vozila s postojećom rezervacijom ugrozilo bi povijest servisa. Tim je zato uveo arhiviranje. [Integracijski test](../backend/src/test/java/hr/fer/zgcustoms/VehicleIntegrationTests.java) provjerava oba učinka iste radnje: vozilo nestaje s aktivnog popisa, a veza s rezervacijom ostaje sačuvana.

Ograničeno radno vrijeme servera utječe i na održavanje. Nakon uvođenja rasporeda od 17 do 22 sata raniji termin kopiranja u 03:30 UTC bio je izvan vremena rada. Novi termin u 18:30 UTC pada unutar rasporeda i zimi i ljeti. [Probna obnova](5-Ispitivanje.md) pokazala je da se prenesena kopija može učitati na drugom računalu.

## 7.3 Budući rad

Sljedeći korisnički tijek povezuje zahtjev vlasnika za termin s odlukom voditelja i dodjelom servisera. Na potvrđeni termin nadovezuju se radni nalog, dodatne ponude i servisna povijest. Za Resend i Stripe planirane su odvojene provjere dostave i naplate. [Sljedivost zahtjeva](2-Analiza-zahtjeva.md#26-sljedivost-zahtjeva) navodi povezane zadatke i ispitne slučajeve.

Za završnu predaju preostaju provjera instalacije, sigurnosti i oporavka na odabranoj reviziji te demonstracija povezanih korisničkih tijekova. [Pregled aktivnosti](A-Pregled-aktivnosti-grupe.md) prati doprinos članova.
