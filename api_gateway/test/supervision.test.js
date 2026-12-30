import test from 'node:test';
import assert from 'node:assert/strict';
import { setup } from './support.mjs';
import { probe } from '../src/supervision.js';

test('monitoring requires an admin and never sends credentials or arbitrary URLs', async t => {
  const requests = [];
  const { url,token } = await setup(t,(req,res) => {
    requests.push({ path: req.url, headers: req.headers });
    if (req.url === '/health') res.statusCode = 403;
    res.end(JSON.stringify({ status:'UP', items:[], issuer:'test' }));
  });
  const path = url + '/api/admin/supervision?target=http://127.0.0.1/forbidden';
  assert.equal((await fetch(path)).status,401);
  assert.equal((await fetch(path,{headers:{authorization:'Bearer '+await token('CUSTOMER')}})).status,403);
  assert.equal(requests.length,0);
  const headers = { authorization:'Bearer '+await token('ADMIN') };
  const [first,second] = await Promise.all([fetch(path,{headers}),fetch(path,{headers})]);
  assert.equal(first.status,200);
  assert.equal(first.headers.get('cache-control'),'no-store');
  const data = await first.json();
  assert.deepEqual(data,await second.json());
  assert.equal(data.services.find(x=>x.name==='Vehicle Catalogue').state,'up');
  assert.equal(data.services.find(x=>x.name==='User Management').state,'unknown');
  assert.equal(data.services.find(x=>x.name==='Reclamations').state,'unset');
  assert.equal(requests.filter(x=>x.path.startsWith('/api/v1/vehicles')).length,1);
  for (const req of requests) {
    assert.equal(req.headers.authorization,undefined);
    assert.equal(req.headers['x-internal-auth-secret'],undefined);
    assert.notEqual(req.path,'/forbidden');
  }
});

test('probes handle down, missing, redirects and invalid responses',async t=>{
  const {target}=await setup(t,(req,res)=>{
    if (req.url==='/health') return res.end('{"status":"DOWN"}');
    if (req.url==='/invalid') return res.end('html');
    res.writeHead(Number(req.url.slice(1)),{location:'/health'}).end();
  });
  for (const [path,state] of [['health','down'],['503','down'],['404','unknown'],['302','unknown'],['invalid','unknown']]) {
    assert.equal((await probe(target+'/'+path)).state,state);
  }
});
