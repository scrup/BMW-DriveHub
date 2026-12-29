"""Run against an isolated copy of the topology, never consume the actual project queues."""
import json
import sys
import time
import uuid
from pathlib import Path
from contextlib import ExitStack
from urllib.request import Request

if __name__ != '__main__':
    raise SystemExit('Use lab.py test')

sys.path.insert(0,str(Path.home()/'.local/share/drivehub-lab/python'))
import pika
import configure as cfg

def check(condition, message):
    if not condition:
        raise RuntimeError(message)

def api(path, method='GET'):
    req = Request('http://127.0.0.1:25672/api/'+path,method=method,
                  headers={'Authorization':'Basic '+cfg.auth})
    with cfg.client.open(req,timeout=10) as res:
        if method == 'GET':
            return json.load(res)

def consume(channel, queue, wait=10):
    until = time.monotonic()+wait
    while time.monotonic() < until:
        method, props, body = channel.basic_get(queue)
        if method:
            return method.delivery_tag, json.loads(body)
        time.sleep(0.1)
    raise TimeoutError(queue)

def forbidden(call):
    try:
        call()
    except pika.exceptions.ChannelClosedByBroker as exc:
        check(exc.reply_code==403, 'Unexpected AMQP error')
        return
    raise AssertionError('Operation should be forbidden')

target = 'drivehub-test-'+uuid.uuid4().hex
queue = 'bmw.fidelity-campaign'
check(api('exchanges/drivehub/bmw.events')['type']=='topic','Invalid exchange')
check({q['name'] for q in api('queues/drivehub')} >= {
    'bmw.'+name+suffix for name, keys in cfg.SUBSCRIPTIONS.items() if keys for suffix in ('','.dead')
},'Missing queues')
print('Live topology OK, RabbitMQ',api('overview')['rabbitmq_version'])
try:
    cfg.provision(target)
    with ExitStack() as stack:
        def connect(name):
            credentials = pika.PlainCredentials(name,cfg.password if name=='bootstrap' else cfg.users[name])
            conn = pika.BlockingConnection(pika.ConnectionParameters('127.0.0.1',5672,target,credentials,
                                                                     blocked_connection_timeout=5))
            stack.callback(conn.close)
            return conn

        clients = {name:connect(name) for name in cfg.PUBLISH}
        admin = connect('bootstrap').channel()
        channels = {name:c.channel() for name,c in clients.items()}
        for channel in channels.values():
            channel.confirm_delivery()

        def publish(channel, key):
            msg = json.loads((cfg.folder/(key+'.schema.json')).read_text())['examples'][0]
            msg['eventId'] = str(uuid.uuid4())
            channel.basic_publish('bmw.events',key,json.dumps(msg).encode(),
                                  pika.BasicProperties(delivery_mode=2,content_type='application/json'),mandatory=True)
            return msg

        for name,keys in cfg.SUBSCRIPTIONS.items():
            for key in keys:
                source = next(n for n,events in cfg.PUBLISH.items() if key in events)
                msg = publish(channels[source],key)
                tag,received = consume(channels[name],'bmw.'+name)
                check(received==msg,'Payload mismatch')
                channels[name].basic_ack(tag)
        print('6 AMQP service logins and 5 bindings OK, publisher confirms and ACK OK')
        source = channels['event']
        receiver = channels['fidelity-campaign']
        msg = publish(source,'event.attended')
        tag,received = consume(receiver,queue)
        receiver.basic_reject(tag,requeue=False)
        tag,dead = consume(admin,queue+'.dead')
        check(dead==msg,'Dead letter mismatch')
        admin.basic_ack(tag)
        print('Dead-letter routing OK')
        msg = publish(source,'event.attended')
        attempts = 0
        while attempts < 6:
            tag,received = consume(receiver,queue)
            check(received==msg,'Unexpected retry payload')
            receiver.basic_reject(tag,requeue=True)
            attempts += 1
            if admin.queue_declare(queue+'.dead',passive=True).method.message_count:
                break
            time.sleep(0.15)
            if admin.queue_declare(queue+'.dead',passive=True).method.message_count:
                break
        tag,dead = consume(admin,queue+'.dead')
        check(dead==msg and attempts==4,'Unexpected delivery count: '+str(attempts))
        admin.basic_ack(tag)
        print('Initial delivery + 3 retries then DLQ OK')
        forbidden(lambda: publish(source,'order.paid'))
        forbidden(lambda: receiver.basic_get('bmw.reservation-order'))
        print('Forbidden routing key and cross-service read both rejected (403)')
finally:
    api('vhosts/'+target,'DELETE')
    print('Removed temporary test vhost')
