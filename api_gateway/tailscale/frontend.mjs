import express from 'express';
import http from 'node:http';
import {fileURLToPath} from 'node:url';
import {status,localIP} from './network.js';

const state=await status();
localIP(state);
const domain=state.Self.DNSName.replace(/\.$/,'');
if (!state.CertDomains?.includes(domain)) throw Error('Enable HTTPS in Tailscale');
const site='https://'+domain;
const login=site+':8443';
const root=fileURLToPath(new URL('../../front/dist-private/',import.meta.url));
const allowedAuth=/^\/(?:resources\/[a-zA-Z0-9_.\/-]+|realms\/car-platform\/(?:protocol\/openid-connect\/(?:auth|token|logout|registrations|login-status-iframe\.html|3p-cookies\/step[12]\.html)|login-actions\/[a-zA-Z0-9_-]+))$/;

function proxy(req,res,auth,account=false) {
  const port=auth?8081:18080;
  const headers={host:'localhost:'+port};
  // Never forward Tailscale identity, client forwarding headers or Gateway trust headers.
  for (const key of ['content-type','content-length','accept','accept-language','user-agent',
      ...(auth?[account?'authorization':'cookie','origin','access-control-request-headers','access-control-request-method']:['authorization'])]) {
    if(req.headers[key]!==undefined) headers[key]=req.headers[key];
  }
  const fail=()=>res.headersSent?res.destroy():res.sendStatus(502);
  const up=http.request({hostname:'127.0.0.1',port,path:req.originalUrl,method:req.method,headers,timeout:30000},r=>{
    const h={...r.headers};
    for(const k of ['connection','keep-alive','transfer-encoding']) delete h[k];
    if(!auth || account) delete h['set-cookie'];
    if(account) h['cache-control']='no-store';
    if(auth){
      if(h.location) h.location=h.location.replace(/^http:\/\/localhost:8081(?=\/)/,login);
      if(h['set-cookie']) h['set-cookie']=h['set-cookie'].map(c=>/;\s*secure\b/i.test(c)?c:c+'; Secure');
    }
    r.on('error',fail);
    if(auth && h['content-type']?.includes('text/html')){
      // no-referrer can make the browser send Origin: null on a form POST.
      // Send only the HTTPS origin, never session parameters from the login URL.
      h['referrer-policy']='strict-origin';
      const chunks=[];
      r.on('data',c=>chunks.push(c));
      r.on('end',()=>{
        // Keep the local issuer and signed token responses untouched.
        const body=Buffer.from(Buffer.concat(chunks).toString().replaceAll('http://localhost:8081/',login+'/'));
        h['content-length']=body.length;
        res.writeHead(r.statusCode,h).end(body);
      });
    } else {
      res.writeHead(r.statusCode,h);
      r.pipe(res);
    }
  });
  up.on('timeout',()=>up.destroy()).on('error',fail);
  req.on('aborted',()=>up.destroy());
  req.pipe(up);
}

for (const auth of [true,false]) {
  const app=express();
  app.disable('x-powered-by');
  app.use((req,res,next)=>{
    res.set('X-Content-Type-Options','nosniff');
    const path=req.path;
    if(req.headers.host!==new URL(auth?login:site).host ||
       !path.startsWith('/') || /\/\/|\\|\.\.|%2e|%2f|%5c/i.test(path)) return res.sendStatus(400);
    if(req.headers.origin && ![site,login].includes(req.headers.origin)) return res.sendStatus(403);
    if(auth){
      if(path==='/realms/car-platform/account'){
        if(!['GET','POST','OPTIONS'].includes(req.method)) return res.sendStatus(405);
        if(req.method!=='OPTIONS' && !/^Bearer \S+$/i.test(req.headers.authorization ?? ''))
          return res.sendStatus(401);
        if(req.method==='POST' && !req.is('application/json')) return res.sendStatus(415);
        return proxy(req,res,true,true);
      }
      if(!allowedAuth.test(path)) return res.sendStatus(404);
      if(path.endsWith('/auth') && req.query.client_id!=='car-platform-spa') return res.sendStatus(403);
      return proxy(req,res,true);
    }
    if(path.startsWith('/api/')) return proxy(req,res,false);
    if(/^\/(realms|resources|@vite|@fs)(\/|$)/.test(path)) return res.sendStatus(404);
    next();
  });
  if(!auth){
    app.use(express.static(root,{index:false,redirect:false}));
    app.get('*',(req,res)=>res.set('Cache-Control','no-cache').sendFile('index.html',{root}));
  }
  app.listen(auth?18444:18443,'127.0.0.1',()=>console.log(auth?login:site));
}
