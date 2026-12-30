"""HTTP checks limited to the loopback ports of the isolated Compose project."""
import base64
import hashlib
from html.parser import HTMLParser
from http.cookiejar import CookieJar, DefaultCookiePolicy
import json
import secrets
import time
from urllib import request, parse, error

KC = 'http://localhost:28081'
REALM = KC+'/realms/car-platform'
OIDC = REALM+'/protocol/openid-connect'
API = KC+'/admin/realms/car-platform'
SPA = 'http://localhost:23000'
NODE = 'http://localhost:28080'
SPRING = 'http://localhost:28090'

class NoRedirect(request.HTTPRedirectHandler):
    def redirect_request(self,*args):
        return None

class Login(HTMLParser):
    action = None
    def handle_starttag(self,tag,attrs):
        if tag=='form' and dict(attrs).get('id')=='kc-form-login':
            self.action=dict(attrs)['action']

def http(url,expected=200,token=None,data=None,method=None,client=None):
    if not url.startswith(tuple(origin+'/' for origin in (KC,NODE,SPRING,SPA))):
        raise ValueError('Unexpected origin')
    headers = {}
    if token:
        headers['Authorization']='Bearer '+token
    if isinstance(data,dict) and (url.endswith('/token') or '/login-actions/' in url):
        data=parse.urlencode(data).encode()
    elif data is not None:
        data=json.dumps(data).encode()
        headers['Content-Type']='application/json'
    req=request.Request(url,data,headers,method=method)
    client=client or request.build_opener(request.ProxyHandler({}),NoRedirect())
    try:
        response=client.open(req,timeout=12)
    except error.HTTPError as exc:
        response=exc
    with response:
        if response.status!=expected:
            raise RuntimeError(f'{req.get_method()} {url.split("?")[0]} expected {expected}, got {response.status}')
        if expected in (302,201):
            return response.headers['Location']
        if expected!=200:
            return
        raw=response.read()
        return json.loads(raw) if 'json' in response.headers.get('Content-Type','') else raw.decode()

def login(username,password):
    # Match browser handling of Secure cookies on localhost, only for this test issuer.
    class LocalIssuer(DefaultCookiePolicy):
        def return_ok_secure(self,cookie,req):
            return req.full_url.startswith(REALM+'/') and req.host=='localhost:28081'
    jar=CookieJar(LocalIssuer())
    browser=request.build_opener(request.ProxyHandler({}),NoRedirect(),request.HTTPCookieProcessor(jar))
    verifier=secrets.token_urlsafe(48)
    challenge=base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).decode().rstrip('=')
    state=secrets.token_hex(16)
    redirect=SPA+'/admin/supervision'
    client='car-platform-spa'
    query=dict(client_id=client,redirect_uri=redirect,response_type='code',scope='openid',
               code_challenge=challenge,code_challenge_method='S256',state=state)
    parser=Login()
    parser.feed(http(OIDC+'/auth?'+parse.urlencode(query),client=browser))
    if not parser.action or not parser.action.startswith(REALM+'/login-actions/'):
        raise RuntimeError('Unexpected login form')
    callback=http(parser.action,302,data=dict(username=username,password=password),client=browser)
    query=parse.parse_qs(parse.urlsplit(callback).query)
    if not callback.startswith(redirect+'?') or query.get('state')!=[state]:
        raise RuntimeError('Invalid login redirect')
    return http(OIDC+'/token',data=dict(grant_type='authorization_code',code=query['code'][0],
                code_verifier=verifier,client_id=client,redirect_uri=redirect))['access_token']

def check(ok,label):
    if not ok:
        raise RuntimeError(label)
    print('OK',label,flush=True)

def ready():
    deadline=time.monotonic()+100
    while True:
        try:
            for gateway in (NODE,SPRING):
                http(gateway+'/api/v1/vehicles')
            http(SPRING+'/health/user-management')
            return
        except (OSError, RuntimeError):
            if time.monotonic() >= deadline:
                raise
            time.sleep(2)

def run(env):
    ready()
    check(http(REALM+'/.well-known/openid-configuration')['issuer']==REALM,'isolated issuer')
    check('id="root"' in http(SPA+'/admin/supervision'),'frontend SPA')
    for gateway in [NODE,SPRING]:
        check(http(gateway+'/health')['status']=='ok',gateway+' health')
        http(gateway+'/api/admin/supervision',401)
        http(gateway+'/api/admin/users',401)
        check(isinstance(http(gateway+'/api/v1/vehicles')['items'],list),gateway+' catalogue and anonymous 401')
    http(SPRING+'/health/user-management')
    http(SPRING+'/swagger-ui/index.html')
    for doc in ['vehicle-catalogue','user-management']:
        spec=http(SPRING+'/v3/api-docs/'+doc)
        check(spec['paths'] and spec['servers'][0]['url']=='/',doc+' OpenAPI via Spring')
    admin=http(KC+'/realms/master/protocol/openid-connect/token',data=dict(client_id='admin-cli',
               grant_type='password',username='lab-admin',password=env['LAB_KC_PASSWORD']))['access_token']
    for role in ('CUSTOMER','ADMIN'):
        username='compose-check-'+secrets.token_hex(6)
        password=secrets.token_urlsafe(32)
        user=dict(username=username,enabled=True,email=username+'@example.invalid',emailVerified=True,
                  firstName='Compose',lastName='Check',credentials=[dict(type='password',temporary=False,value=password)])
        location=http(API+'/users',201,admin,user)
        if not location.startswith(API+'/users/') or location.count('/')!=API.count('/')+2:
            raise RuntimeError('Unexpected user location')
        try:
            http(location+'/role-mappings/realm',204,admin,[http(API+'/roles/'+role,token=admin)])
            token=login(username,password)
            for gateway in (NODE,SPRING):
                expected=200 if role=='ADMIN' else 403
                http(gateway+'/api/admin/users?max=1',expected,token)
                info=http(gateway+'/api/admin/supervision',expected,token)
                if expected==200:
                    check(info['mode']=='Docker','supervision Docker')
                    for row in info['services']:
                        if row['group']=='Platform' or row['name'] in ['Vehicle Catalogue','User Management']:
                            check(row['state']=='up',row['name']+' ready')
                print('OK',gateway,role,expected,flush=True)
        finally:
            http(location,204,admin,method='DELETE')
