import test from 'node:test';
import assert from 'node:assert/strict';
import net from 'node:net';
import { once } from 'node:events';
import { relayPeers, config, valid, localIP, authorized, permits, outgoing } from '../tailscale/network.js';

const ip = '100.67.0.2';
const self = '100.67.0.1';
const state = {BackendState:'Running',Self:{TailscaleIPs:[self]},Peer:{a:{Online:true,TailscaleIPs:[ip]}}};
const interfaces = {Tailscale:[{address:self}]};
const peers = {fidelity:null,reservation:null,maintenance:{ip,share:[8761]},event:null};

test('Tailscale only accepts literal peer IPv4 addresses and fixed sharing ports', () => {
  for (const bad of ['192.168.0.151','127.0.0.1','100.63.0.4','100.128.0.1','100.100.100.100','example.com',null]) {
    assert.equal(valid(bad),false);
    assert.throws(()=>config({...peers,event:{ip:bad,share:[]}}));
  }
  assert.throws(()=>config({...peers,event:{ip,share:[8081]}}));
  assert.throws(()=>config({...peers,event:{ip,share:[],port:22}}));
  assert.throws(()=>config({...peers,reclamation:{ip,share:[]}}));
  assert.throws(()=>config({...peers,reclamation:{ip,share:[],port:8081}}));
  assert.equal(config({...peers,reclamation:null}).reclamation,null);
  assert.equal(permits(config(peers),ip,8761),true);
  assert.equal(permits(peers,ip,8083),false);
  assert.equal(permits(peers,self,8761),false);
});

test('Tailscale requires local interface, connected client and online peer', () => {
  assert.equal(localIP(state,interfaces),self);
  assert.throws(()=>localIP(state,{WiFi:interfaces.Tailscale}));
  assert.throws(()=>localIP({...state,BackendState:'NeedsLogin'},interfaces));
  assert.equal(authorized(state,ip,self),true);
  assert.equal(authorized(state,ip,ip),false);
  assert.equal(authorized({...state,Peer:{}},ip,self),false);
  assert.equal(authorized({...state,Peer:{a:{Online:false,TailscaleIPs:[ip]}}},ip,self),false);
});

test('Missing colleague closes local socket without any forwarding',async t=>{
  const server=await outgoing(null,3006,self);
  t.after(()=>server.close());
  assert.equal(server.address().address,'127.0.0.1');
  const socket=net.connect(server.address().port,'127.0.0.1');
  socket.resume();
  await once(socket,'close');
});

test('Catalogue access is inbound only and preserves existing grants', () => {
  const reader = '100.67.0.3';
  const inbound = relayPeers(peers,[reader,ip],self);
  assert.equal(permits(inbound,reader,8083),true);
  assert.equal(permits(inbound,reader,8761),false);
  assert.equal(permits(inbound,ip,8761),true);
  assert.equal(permits(inbound,ip,8083),true);
  assert.equal(permits(inbound,'100.67.0.4',8083),false);
  assert.equal(permits(peers,ip,8083),false);
  for (const invalid of [null,reader,[self],['192.168.0.1']])
    assert.throws(()=>relayPeers(peers,invalid,self));
});
