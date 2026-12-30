"""Run only the local migration smoke test in a new PostgreSQL single-user cluster. No socket."""
from pathlib import Path
from tempfile import TemporaryDirectory
from subprocess import run, PIPE, STDOUT
import os
import secrets
import re

bin_dir = Path(os.environ["LOCALAPPDATA"]) / "BMWCatalogue/pgsql/bin"
folder = Path(__file__).resolve().parent / "src/main/resources/db/migration"
scripts = sorted(folder.glob("V*__*.sql"), key=lambda path: int(path.name.split("__")[0][1:]))
sql = ["CREATE SCHEMA catalogue;"] + [file.read_text(encoding="utf-8-sig") for file in scripts]
sql.append("""
DO $check$
DECLARE
    car uuid := gen_random_uuid();
    category uuid := gen_random_uuid();
    model uuid := gen_random_uuid();
    dealer uuid := gen_random_uuid();
BEGIN
    INSERT INTO catalogue.categories(id,nom) VALUES (category,'Test');
    INSERT INTO catalogue.modeles_vehicules(id,categorie_id,nom,motorisation,carburant,puissance,prix_base,annee_modele)
      VALUES (model,category,'Test','V6','ESSENCE',150,10000,2025);
    INSERT INTO catalogue.concessions VALUES (dealer,'Test','Rue','Tunis','111');
    INSERT INTO catalogue.exemplaires_vehicules(id,modele_id,concession_id,vin,couleur,kilometrage,statut)
      VALUES (car,model,dealer,'WBA12345678901234','Bleu',0,'RESERVE');
    INSERT INTO catalogue.stock_holds VALUES(gen_random_uuid(),car,'HELD');
    BEGIN
        INSERT INTO catalogue.stock_holds VALUES(gen_random_uuid(),car,'HELD');
        RAISE EXCEPTION 'Duplicate hold accepted';
    EXCEPTION WHEN unique_violation THEN NULL;
    END;
    BEGIN
        UPDATE catalogue.exemplaires_vehicules SET statut='DISPONIBLE' WHERE id=car;
        RAISE EXCEPTION 'Unprotected update';
    EXCEPTION WHEN check_violation THEN NULL;
    END;
    BEGIN
        DELETE FROM catalogue.exemplaires_vehicules WHERE id=car;
        RAISE EXCEPTION 'Unprotected delete';
    EXCEPTION WHEN check_violation THEN NULL;
    END;
    UPDATE catalogue.stock_holds SET state='RELEASED' WHERE instance_id=car;
    UPDATE catalogue.exemplaires_vehicules SET statut='DISPONIBLE' WHERE id=car;
    RAISE LOG 'STOCK_CHECK_OK';
END $check$;
""")
with TemporaryDirectory(prefix="drivehub-stock-") as work:
    cluster = Path(work) / "cluster"
    key = Path(work) / "key"
    key.write_text(secrets.token_hex(32), encoding="ascii")
    run([bin_dir / "initdb.exe","-D",cluster,"--no-locale","-E","UTF8","-A","scram-sha-256",
         "--pwfile",key,"--no-sync"],check=True,stdout=PIPE)
    commands = "\n\n".join(re.sub(r"\n\s*\n", "\n", q.strip()) for q in sql) + "\n\n"
    check = run([bin_dir / "postgres.exe","--single","-D",cluster,"-j","-c","exit_on_error=off","postgres"],
                input=commands.encode(), stdout=PIPE, stderr=STDOUT,timeout=60)
    if check.returncode or b"ERROR:" in check.stdout or b"LOG:  STOCK_CHECK_OK" not in check.stdout:
        raise SystemExit(check.stdout.decode(errors="replace")[:1250])
    print(f"{len(scripts)} migrations and SQL hold constraints OK")
