"""Run the full Compose stack from WSL, separate from the Windows services."""
import os
from pathlib import Path
import secrets
import subprocess
import sys
from urllib.request import build_opener, ProxyHandler
from time import sleep

ROOT = Path(__file__).resolve().parents[2]
HOME = Path.home()/".config/drivehub-compose"
ENV = HOME/"lab.env"
PROJECT = "drivehub-compose"
NAMES = """LAB_CATALOGUE_PASSWORD LAB_IDENTITY_PASSWORD LAB_KC_PASSWORD LAB_USER_SECRET LAB_NODE_SECRET
RABBIT_ADMIN_PASSWORD RABBIT_MONITOR_PASSWORD RABBIT_VEHICLE_CATALOGUE_PASSWORD RABBIT_RESERVATION_ORDER_PASSWORD
RABBIT_FIDELITY_CAMPAIGN_PASSWORD RABBIT_MAINTENANCE_PASSWORD RABBIT_EVENT_PASSWORD RABBIT_RECLAMATION_PASSWORD""".split()

def settings():
    os.umask(0o077)
    HOME.mkdir(exist_ok=True,parents=True)
    if not ENV.exists():
        if subprocess.check_output(["docker","volume","ls","-q","--filter","label=com.docker.compose.project="+PROJECT]):
            sys.exit("Existing volumes without credentials. Restore lab.env first.")
        with ENV.open("x") as out:
            for key in NAMES:
                print(key+"="+secrets.token_hex(32), file=out)
    if ENV.stat().st_mode & 0o077:
        sys.exit("Protect lab.env before running.")
    values = dict(line.split("=",1) for line in ENV.read_text().splitlines() if line.strip())
    if set(values)!=set(NAMES) or any(len(v)<32 for v in values.values()):
        sys.exit("Incomplete lab credentials")
    return values

def dc(*args):
    return subprocess.run(["docker","compose","--env-file",str(ENV),"-p",PROJECT,
                           "-f","compose.lab.json",*args],cwd=ROOT,check=True,
                          env={**os.environ,**settings()})

def main():
    action = sys.argv[1] if len(sys.argv)==2 else "status"
    dc("config","--quiet")
    if action == "status":
        dc("ps","-a")
    elif action == "stop":
        dc("stop")
    elif action == "start":
        dc("build")
        dc("up","-d","--wait","rabbit")
        for _ in range(30):
            try:
                with build_opener(ProxyHandler({})).open("http://127.0.0.1:35672/",timeout=2):
                    break
            except OSError:
                sleep(1)
        else:
            sys.exit("RabbitMQ management not ready")
        subprocess.run([sys.executable,"-B","infra/rabbitmq/configure.py","--apply-compose"],cwd=ROOT,
                       env={**os.environ,**{k:v for k,v in settings().items() if k.startswith("RABBIT_")}},check=True)
        dc("up","-d","--no-build","--wait","--wait-timeout","360")
    elif action == "recovery":
        import verify
        # Only the isolated project's vehicle container can be stopped here.
        verify.ready()
        try:
            dc("stop","vehicle")
            verify.http(verify.NODE+"/api/v1/vehicles",502)
            verify.http(verify.SPRING+"/api/v1/vehicles",503)
            print("OK isolated outage: Node 502, Spring 503",flush=True)
        finally:
            dc("start","vehicle")
        verify.ready()
        verify.run(settings())
    elif action == "test":
        import verify
        verify.run(settings())
    else:
        sys.exit("Use start, status, test, recovery or stop")

if __name__=="__main__":
    main()
