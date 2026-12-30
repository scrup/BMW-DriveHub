"""Test vhost only. Run through check-stock-events.py."""
import json
import os
import re
import sys
import uuid
from pathlib import Path
from urllib.request import Request

action, target = sys.argv[1:]
if not re.fullmatch('drivehub-test-[0-9a-f]{32}',target):
    raise SystemExit('Invalid fixture id')
os.environ.update(json.loads((Path.home()/'.config/drivehub-lab/rabbit.json').read_text()))
sys.argv = [sys.argv[0]]
import configure as cfg

if action == 'setup':
    cfg.provision(target)
elif action == 'check':
    sys.path.insert(0,str(Path.home()/'.local/share/drivehub-lab/python'))
    import pika
    creds = pika.PlainCredentials('reservation-order',cfg.users['reservation-order'])
    conn = pika.BlockingConnection(pika.ConnectionParameters('127.0.0.1',5672,target,creds))
    channel = conn.channel()
    ids = set()
    schema = json.loads((cfg.folder/'vehicle.stock.low.schema.json').read_text())
    for quantity in (0,1):
        method,props,body = channel.basic_get('bmw.reservation-order')
        assert method and method.routing_key == 'vehicle.stock.low' and method.exchange == 'bmw.events'
        msg = json.loads(body)
        assert set(msg) == set(schema['required'])
        for name,rule in schema['properties'].items():
            if 'const' in rule:
                assert msg[name] == rule['const']
        assert msg['eventId'] == props.message_id and props.delivery_mode == 2
        assert msg['occurredAt'].endswith('Z')
        assert msg['data']['quantity'] == quantity
        assert set(msg['data']) == set(schema['properties']['data']['required'])
        uuid.UUID(msg['data']['modelId'])
        uuid.UUID(msg['data']['dealershipId'])
        uuid.UUID(msg['correlationId'])
        ids.add(uuid.UUID(msg['eventId']))
        channel.basic_ack(method.delivery_tag)
    assert len(ids)==2 and not channel.basic_get('bmw.reservation-order')[0]
    conn.close()
    print('Verified 2 distinct persistent v1 alerts received, quantities 0 and 1, no extra messages')
elif action == 'cleanup':
    req = Request('http://127.0.0.1:25672/api/vhosts/'+target,method='DELETE',
                  headers={'Authorization':'Basic '+cfg.auth})
    with cfg.client.open(req,timeout=10):
        print('Temporary RabbitMQ vhost removed')
else:
    raise SystemExit('Unknown action')
