# Running Cues

Run these in the folder with `docker-compose.yml`. Each works in PowerShell, Bash and sh. In Git Bash on Windows, run `export MSYS_NO_PATHCONV=1` first.

## Start and stop

`docker compose stop` stops Cues and `docker compose up -d` starts it again. Your data stays. Run `./setup.sh` (or `setup.ps1`) again to see the link and password.

## Look around with sample data

Set `CUES_DEMO=true` in `.env`, run `docker compose up -d` and open the account `demo-3377` on the support page.

## Serve on a public domain

The setup does this when you type an address for Cues. To add one later, point the domain at the server, open ports 80 and 443, set `CUES_DOMAIN` to the domain and `COMPOSE_PROFILES=https` in `.env`, then run `docker compose up -d`. Caddy gets the certificate by itself.

## Link from your help desk

Link to an account from your help desk with `https://your-cues-server/support/?account=ACCOUNT_ID`. Add `&from=2026-11-01&to=2026-11-30` for a date range. Open it as a link in a new tab. The support view refuses to load inside a frame, so it cannot sit in a help desk sidebar.

## Hold a dispute

During a dispute, **Hold for dispute** on a trail keeps its old steps from being deleted until a rep releases the hold. Both actions are recorded in the trail. A hold does not bring back steps already deleted.

## Back up

```sh
docker compose exec db pg_dump -U cues -d cues -Fc -f /tmp/cues.dump
docker compose cp db:/tmp/cues.dump cues.dump
docker compose exec db rm /tmp/cues.dump
```

Keep `cues.dump` and a copy of `.env` somewhere safe and private. The dump holds every trail, and `.env` holds the secrets.

## Restore

This replaces everything in the database with the backup.

```sh
docker compose stop cues
docker compose cp cues.dump db:/tmp/cues.dump
docker compose exec db pg_restore -U cues -d cues --clean --if-exists --single-transaction /tmp/cues.dump
docker compose exec db rm /tmp/cues.dump
docker compose start cues
```

Steps recorded after the backup was taken are lost. Run any customer erasures done since the backup again. On a new machine, put the saved `.env` in place and run `docker compose up -d --build` before restoring.

## Upgrade

Back up first. Get the new version of the code, then:

```sh
docker compose up -d --build
```

The database updates itself on start. A database used by a newer version is not supported by an older one, so to go back, return to the old code and restore the backup. If `cues.js` changed, update the `integrity` value in your script tag, if you use one.

## Erase a customer

Deletes one account's whole trail for good, even when it is on hold. Replace both `ACCOUNT_ID`s:

```sh
docker compose exec db psql -U cues -d cues -v ON_ERROR_STOP=1 -c "begin; delete from chain_heads where account = 'ACCOUNT_ID'; delete from steps where account = 'ACCOUNT_ID'; commit;"
```

Stop signing tokens for the account first, or new steps start a new trail. Tokens already handed out work until they expire. Backups still hold the old trail until you delete them.

## Change the secrets

| Secret | What happens when you change it |
| --- | --- |
| `CUES_SIGNING_SECRET` | Every token already handed out stops working. Change it in your backend at the same time. |
| `CUES_SERVER_KEY` | Change it in your backend at the same time. |
| `CUES_ADMIN_PASSWORD`, `CUES_REPS` | Takes effect after `docker compose up -d`. |
| `CUES_DB_PASSWORD` | The database keeps its first password. Change it there first with `docker compose exec db psql -U cues -d cues -c "\password"`. |

If you recreate `.env`, run `docker compose down -v` first. This deletes stored data.
