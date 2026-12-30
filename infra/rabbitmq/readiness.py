"""Read-only probe. Return only a fixed status, never account data or response bodies."""
import base64
import json
import os
from pathlib import Path
import stat
from urllib import error, request


class NoRedirect(request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def readiness():
    path = Path.home() / ".config/drivehub-lab/rabbit.json"
    try:
        info = path.lstat()
        if not stat.S_ISREG(info.st_mode) or info.st_uid != os.getuid() or stat.S_IMODE(info.st_mode) != 0o600:
            return "unset"
        password = json.loads(path.read_text())["RABBIT_MONITOR_PASSWORD"]
        if not isinstance(password, str) or not password:
            return "unset"
    except (OSError, ValueError, KeyError, TypeError):
        return "unset"

    client = request.build_opener(request.ProxyHandler({}), NoRedirect())
    token = base64.b64encode(("monitor:" + password).encode()).decode()
    req = request.Request("http://127.0.0.1:25672/api/health/checks/ready-to-serve-clients",
                          headers={"Authorization": "Basic " + token})
    try:
        with client.open(req, timeout=2) as response:
            if response.status == 200 and json.loads(response.read(4096)).get("status") == "ok":
                return "ready"
    except error.HTTPError as exc:
        if exc.code == 503:
            return "down"
        if exc.code in (401, 403):
            return "denied"
    except (OSError, ValueError, AttributeError):
        pass
    return "unreachable"


if __name__ == "__main__":
    print(readiness())
