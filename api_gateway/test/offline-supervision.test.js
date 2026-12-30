import test from 'node:test';
import assert from 'node:assert/strict';
import { registration, probe, requireAdmin, labRabbit } from '../src/supervision.js';

test('Registry absence, outage and multiple instances are distinct', () => {
  assert.equal(registration(undefined,'EVENT'),'Unknown');
  assert.equal(registration([],'EVENT'),'Absent');
  assert.equal(registration([{name:'EVENT',instance:[{status:'DOWN'}]}],'EVENT'),'Not UP');
  assert.equal(registration([{name:'EVENT',instance:[{status:'DOWN'},{status:'UP'}]}],'EVENT'),'UP');
});

test('Admin gate rejects customer with 403', () => {
  const response = {status(code){this.code=code;return this},json(){return this.code}};
  assert.equal(requireAdmin({identity:{roles:['CUSTOMER']}},response,()=>false),403);
  assert.equal(requireAdmin({identity:{roles:['ADMIN']}},response,()=>true),true);
});

test('Probe detects loss and recovery using a mock transport',async t=>{
  const url='http://unit.invalid/v3/api-docs/example';
  const stub=t.mock.method(globalThis,'fetch',async()=>Response.json({openapi:'3.1',paths:{'/test':{}}}));
  assert.equal((await probe(url)).state,'up');
  stub.mock.mockImplementationOnce(async()=>{throw new Error('offline')});
  assert.equal((await probe(url)).state,'down');
  assert.equal((await probe(url)).state,'up');
  stub.mock.mockImplementationOnce(async()=>Response.json({}));
  assert.equal((await probe(url)).state,'unknown');
});

test('Local RabbitMQ readiness fails closed without exposing WSL output', async () => {
  for (const [code,state] of [['ready','up'],['down','down'],['stopped','down'],['denied','unknown'],
      ['unset','unset'],['unreachable','unknown'],['unexpected output','unknown']]) {
    const result = await labRabbit(async () => code);
    assert.equal(result.state,state);
    assert.ok(result.latency >= 0);
    assert.ok(!result.detail.includes('unexpected output'));
  }
  const failure = await labRabbit(async () => { throw new Error('private diagnostic'); });
  assert.equal(failure.state,'unknown');
  assert.ok(!JSON.stringify(failure).includes('private diagnostic'));
});

test('Fidelity accepts exact Axum health text and JSON without accepting arbitrary 200 responses', async t => {
  const url = 'http://unit.invalid/health';
  const stub = t.mock.method(globalThis,'fetch',async()=>new Response('ok\n'));
  assert.equal((await probe(url,undefined,'fidelity')).state,'up');
  assert.equal((await probe(url)).state,'unknown');
  stub.mock.mockImplementationOnce(async()=>new Response('<html>ok</html>'));
  assert.equal((await probe(url,undefined,'fidelity')).state,'unknown');
  stub.mock.mockImplementationOnce(async()=>Response.json({status:'DOWN'}));
  assert.equal((await probe(url,undefined,'fidelity')).state,'down');
});
