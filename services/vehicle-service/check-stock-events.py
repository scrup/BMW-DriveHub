"""Windows only. New loopback PostgreSQL cluster and unique RabbitMQ vhost per run."""
from pathlib import Path
from subprocess import run, PIPE, STDOUT
from tempfile import TemporaryDirectory
import os
import secrets
import socket
import uuid
import sys

if sys.argv[1:] not in ([], ['--concurrency']):
    sys.exit('Use --concurrency for PostgreSQL only')
concurrency = '--concurrency' in sys.argv
suite = 'StockServiceIT' if concurrency else 'StockAlertIT'

root = Path(__file__).resolve().parents[2]
bin_dir = Path(os.environ['LOCALAPPDATA'])/'BMWCatalogue/pgsql/bin'
vhost = 'drivehub-test-'+uuid.uuid4().hex
wsl = ['wsl.exe','-d','Ubuntu','--','python3','-B']
def fixture(action):
    run([*wsl,'infra/rabbitmq/stock_fixture.py',action,vhost],cwd=root,check=True)

password = secrets.token_hex(32) if concurrency else run([*wsl,'-I','-c',"import json,pathlib; print(json.loads((pathlib.Path.home()/'.config/drivehub-lab/rabbit.json').read_text())['RABBIT_VEHICLE_CATALOGUE_PASSWORD'])"],
               check=True,stdout=PIPE,text=True).stdout.strip()
with TemporaryDirectory(prefix='drivehub-vehicle-it-') as tmp:
    data = Path(tmp)/'pg'
    key = Path(tmp)/'pw'
    key.write_text(secrets.token_hex(32),encoding='ascii')
    run([bin_dir/'initdb.exe','-D',data,'--no-locale','-E','UTF8','-U','stock_it','-A','scram-sha-256',
         '--pwfile',key,'--no-sync'],check=True,stdout=PIPE)
    with socket.socket() as sock:
        sock.bind(('127.0.0.1',0))
        port = sock.getsockname()[1]
    ctl = [bin_dir/'pg_ctl.exe','-D',data,'-w']
    run([*ctl,'-l',Path(tmp)/'pg.log','-o',f'-h 127.0.0.1 -p {port}','start'],check=True)
    try:
        if not concurrency: fixture('setup')
        env = dict(os.environ,CATALOGUE_TEST_URL=f'jdbc:postgresql://127.0.0.1:{port}/postgres',
                   CATALOGUE_TEST_USER='stock_it',CATALOGUE_TEST_PASSWORD=key.read_text(),
                   STOCK_TEST_VHOST=vhost,RABBIT_VEHICLE_CATALOGUE_PASSWORD=password,
                   VEHICLE_RABBIT_HOST='127.0.0.1',SPRING_RABBITMQ_PORT='5672',EUREKA_ENABLED='false')
        if concurrency: env.update(VEHICLE_STOCK_PUBLISH="false")
        result = run(['mvn.cmd','-B','-ntp','-o','-DforkCount=0','-Dtest='+suite,'test'],
                     cwd=Path(__file__).parent,env=env,stdout=PIPE,stderr=STDOUT,timeout=180)
        for line in result.stdout.decode(errors='replace').splitlines():
            if any(x in line for x in ['Caused by:', 'Tests run:', 'BUILD ', 'Stock alert ', '[ERROR]', 'Expecting actual','Failed to execute goal']):
                print(line.replace(password,'[redacted]').replace(key.read_text(),'[redacted]')[:350])
        result.check_returncode()
        if not concurrency: fixture('check')
    finally:
        try:
            run([*ctl,'-m','fast','stop'],check=True)
        finally:
            if not concurrency: fixture('cleanup')
