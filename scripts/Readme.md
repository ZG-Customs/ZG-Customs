# Priprema lokalnog okruženja

Iz korijena projekta pokrenite `bash scripts/init-env.sh`. Skripta koristi OpenSSL za generiranje dviju lozinki, upisuje lokalne portove i ograničava pristup novoj datoteci `.env`. Ako datoteka već postoji, prekida rad bez prepisivanja.

Za drugi naziv datoteke proslijedite putanju kao prvi argument i koristite istu putanju uz `docker compose --env-file`. Privatne datoteke držite izvan Gita.

- [Lokalno pokretanje](../docs/deployment.md#lokalno-pokretanje)
- [Vanjska prijava](../docs/oidc.md) i [Resend](../docs/notifications.md) zahtijevaju dodatne postavke.
- [Skripte za objavu i kopiranje baze](../ops/) opisane su u [operativnom vodiču](../docs/deployment.md#provjere-i-postavljanje-iz-githuba).
