"""Windows WSL helper. Select only the RabbitMQ service from the Compose lab."""
from pathlib import Path
import json
import os
import secrets
import subprocess
import sys
import time
import stat
import urllib.request
import base64

here = Path(__file__).resolve().parent
root = here.parents[1]
config = Path.home() / '.config/drivehub-lab/rabbit.json'
os.umask(0o077)
action = sys.argv[1] if len(sys.argv) == 2 else 'status'
if action not in ('start','status','test','stop'):
    sys.exit('Use start, status, test or stop')
if not config.exists() and action == 'start':
    if subprocess.run(['docker','volume','inspect','drivehub-lab_rabbitdata'],
                      stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL).returncode == 0:
        sys.exit('Existing volume without local credentials. Restore the original credentials.')
    config.parent.mkdir(mode=0o700,parents=True,exist_ok=True)
    names = 'ADMIN MONITOR VEHICLE_CATALOGUE RESERVATION_ORDER FIDELITY_CAMPAIGN MAINTENANCE EVENT RECLAMATION'
    with config.open('x') as stream:
        json.dump({'RABBIT_'+n+'_PASSWORD':secrets.token_hex(32) for n in names.split()},stream)
if not config.is_file() or stat.S_IMODE(config.stat().st_mode) != 0o600:
    sys.exit('Missing or insufficiently protected lab credentials')
keys = json.loads(config.read_text())
full = json.loads((root / 'compose.lab.json').read_text())
rabbit = full['services']['rabbit']
rabbit['ports'] = ['127.0.0.1:25672:15672','127.0.0.1:5672:5672']
lab = dict(name='drivehub-lab',services={'rabbit':rabbit},networks={'app':{}},volumes={'rabbitdata':{}})

def compose(*args):
    subprocess.run(['docker','compose','--env-file','/dev/null','-f','-',*args],
                   cwd=root,input=json.dumps(lab),text=True,check=True,
                   env={**os.environ,'RABBIT_ADMIN_PASSWORD':keys['RABBIT_ADMIN_PASSWORD']})

if action == 'stop':
    compose('stop','rabbit')
    sys.exit(0)
if action == 'start':
    compose('config','--quiet')
    compose('up','-d','--no-deps','--wait','rabbit')
    for attempt in range(30):
        try:
            with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(
                    'http://127.0.0.1:25672/',timeout=2):
                break
        except OSError:
            time.sleep(1)
    else:
        sys.exit('Management not ready')
    # Avoid resetting accounts on every start of an existing volume.
    marker = config.parent/'configured-volume'
    volume_id = subprocess.check_output(['docker','volume','inspect','drivehub-lab_rabbitdata',
                                         '--format','{{.CreatedAt}}'],text=True).strip()
    if not marker.exists() or marker.read_text() != volume_id:
        subprocess.run([sys.executable,'-B',str(here/'configure.py'),'--apply'],check=True,env={**os.environ,**keys})
        marker.write_text(volume_id)
compose('ps','rabbit')
auth = base64.b64encode(('monitor:'+keys['RABBIT_MONITOR_PASSWORD']).encode()).decode()
req = urllib.request.Request('http://127.0.0.1:25672/api/health/checks/ready-to-serve-clients',
                             headers={'Authorization':'Basic '+auth})
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*args):
        return None
with urllib.request.build_opener(urllib.request.ProxyHandler({}),NoRedirect()).open(req,timeout=5) as res:
    if json.load(res).get('status') != 'ok':
        sys.exit('Readiness failed')
print('RabbitMQ ready (monitor)')
if action == 'test':
    subprocess.run([sys.executable,'-B',str(here/'check_amqp.py')],check=True,env={**os.environ,**keys})
