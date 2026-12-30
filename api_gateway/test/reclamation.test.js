import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {setup} from './support.mjs';
import {probe} from '../src/supervision.js';

const path='/api/v1/reclamations';
test('Reclamations: signed identity only, restricted administration and routes',async t=>{
  const calls=[];
  const secret=randomUUID();
  const {url,token}=await setup(t,(req,res,body)=>{
    calls.push({headers:req.headers,path:req.url,body});
    res.end('{}');
  },{reclamation:true,reclamationSecret:secret});
  const id=randomUUID();
  const headers={authorization:'Bearer '+await token('CUSTOMER'),cookie:'private=1',
    'x-internal-auth-secret':'spoof','x-authenticated-user-email':'spoof',
    'x-authenticated-role':'ADMIN','x-authenticated-client-id':'other','content-type':'application/json'};
  assert.equal((await fetch(url+path)).status,401);
  assert.equal((await fetch(url+path+'/'+id+'/status',{method:'PATCH',headers})).status,403);
  assert.equal((await fetch(url+path+'/stream',{headers})).status,404);
  assert.equal(calls.length,0);
  for(const suffix of ['?page=1','', '/'+id+'/replies','/'+id+'/satisfaction']){
    const opts=suffix.startsWith('?')?{headers}:{headers,method:'POST',body:'{}'};
    assert.equal((await fetch(url+path+suffix,opts)).status,200);
    const {headers:h,path:actual}=calls.at(-1);
    assert.equal(actual,path+suffix);
    assert.equal(h.authorization,undefined);
    assert.equal(h.cookie,undefined);
    assert.equal(h['x-authenticated-user-email'],undefined);
    assert.equal(h['x-authenticated-client-id'],'user1');
    assert.equal(h['x-authenticated-role'],'CUSTOMER');
    assert.equal(h['x-internal-auth-secret'],secret);
  }
  headers.authorization='Bearer '+await token('ADMIN');
  assert.equal((await fetch(url+path+'/'+id+'/status',{method:'PATCH',headers,body:'{}'})).status,200);
  assert.equal(calls.at(-1).headers['x-authenticated-role'],'ADMIN');
});
test('Missing secret leaves health only; verify MongoDB',async t=>{
  let database='connected';
  const {url,target,token}=await setup(t,(_,res)=>res.end(JSON.stringify({status:'ok',service:'reclamation-service',database})),{reclamation:true});
  assert.equal((await fetch(url+path,{headers:{authorization:'Bearer '+await token('ADMIN')}})).status,503);
  const health=()=>probe(target+'/health',undefined,'reclamation');
  assert.equal((await health()).state,'up');
  database='disconnected';
  assert.equal((await health()).state,'down');
});
