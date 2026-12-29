"""Validate contracts offline. --apply targets the dedicated local Docker broker only."""
import base64
import json
import os
import re
import sys
import uuid
from datetime import datetime
from pathlib import Path
from urllib import request, error

SUBSCRIPTIONS = {
    "vehicle-catalogue": [],
    "reservation-order": ["vehicle.stock.low"],
    "maintenance": [],
    "event": [],
    "reclamation": [],
    "fidelity-campaign": ["order.paid", "order.cancelled", "maintenance.completed", "event.attended"],
}
PUBLISH = {name: [] for name in SUBSCRIPTIONS}
folder = Path(__file__).resolve().parents[2] / "shared/contracts/events/v1"
ids = set()
for file in sorted(folder.glob("*.schema.json")):
    schema = json.loads(file.read_text(encoding="utf8"))
    message = schema["examples"][0]
    for section, obj in [(schema, message), (schema["properties"]["data"], message["data"])]:
        assert set(section["required"]) == set(section["properties"]) == set(obj)
        for key, rule in section["properties"].items():
            if "const" in rule:
                assert obj[key] == rule["const"]
            if rule.get("type") == "integer":
                assert type(obj[key]) is int and obj[key] >= rule["minimum"]
            if rule.get("type") == "string":
                assert isinstance(obj[key], str) and obj[key]
    uid = uuid.UUID(message["eventId"])
    assert uid not in ids
    ids.add(uid)
    uuid.UUID(message["correlationId"])
    assert message["occurredAt"].endswith("Z")
    datetime.fromisoformat(message["occurredAt"].replace("Z", "+00:00"))
    assert file.name == message["eventType"] + ".schema.json"
    PUBLISH[message["producer"].removesuffix("-service")].append(message["eventType"])
assert len(ids) == 10
assert all(key in sum(PUBLISH.values(), []) for keys in SUBSCRIPTIONS.values() for key in keys)
print("10 contracts checked. Producers and subscriptions resolved.")
if sys.argv[1:] != ["--apply"]:
    sys.exit(0 if len(sys.argv) == 1 else 2)

users = {name: os.environ["RABBIT_" + name.upper().replace("-", "_") + "_PASSWORD"]
         for name in [*PUBLISH, "monitor"]}
password = os.environ["RABBIT_ADMIN_PASSWORD"]
values = [*users.values(), password]
if len(set(values)) != len(values) or any(len(v) < 32 for v in values):
    sys.exit("Use distinct secrets of at least 32 characters.")
auth = base64.b64encode(("bootstrap:" + password).encode()).decode()

class NoRedirect(request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None

client = request.build_opener(request.ProxyHandler({}), NoRedirect())

def put(path, body, method="PUT"):
    req = request.Request("http://127.0.0.1:25672/api/" + path, json.dumps(body).encode(),
                          {"Authorization": "Basic " + auth, "Content-Type": "application/json"}, method=method)
    try:
        with client.open(req, timeout=5):
            pass
    except error.URLError as exc:
        sys.exit(f"{method} {path} failed ({getattr(exc,'code','unreachable')})")

def allowed(keys):
    return "^(" + "|".join(map(re.escape, keys)) + ")$" if keys else "(?!)"

put("vhosts/drivehub", {})
for exchange, kind in [("bmw.events","topic"), ("bmw.dead","direct")]:
    put("exchanges/drivehub/" + exchange, dict(type=kind, durable=True, auto_delete=False, internal=False, arguments={}))
for name, secret in users.items():
    put("users/" + name, dict(password=secret, tags="monitoring" if name == "monitor" else ""))
    keys = SUBSCRIPTIONS.get(name, [])
    queue = "bmw." + name
    if keys:
        for q, args in [(queue+".dead", {}), (queue, {"x-delivery-limit":3, "x-dead-letter-exchange":"bmw.dead",
                                                     "x-dead-letter-routing-key":queue})]:
            put("queues/drivehub/"+q, dict(durable=True, auto_delete=False, arguments={"x-queue-type":"quorum", **args}))
        put("bindings/drivehub/e/bmw.dead/q/"+queue+".dead", dict(routing_key=queue, arguments={}), "POST")
        for key in keys:
            put("bindings/drivehub/e/bmw.events/q/"+queue, dict(routing_key=key, arguments={}), "POST")
    put("permissions/drivehub/"+name, dict(configure=allowed([]), write=allowed(["bmw.events"] if name in PUBLISH else []),
                                          read=allowed([queue] if keys else [])))
    if name in PUBLISH:
        put("topic-permissions/drivehub/"+name, dict(exchange="bmw.events", write=allowed(PUBLISH[name]), read=allowed([])))
print("Dedicated vhost configured.")
