const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const { execFileSync } = require('node:child_process');
const path = require('node:path');
const assets = path.resolve(__dirname, '../app/src/main/assets');
const file = path.join(assets, 'server.mjs');
execFileSync(process.execPath, ['--check', file], { stdio: 'inherit' });
const server = fs.readFileSync(file, 'utf8');
const html = fs.readFileSync(path.join(assets, 'configure.html'), 'utf8');
for (const [, script] of html.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/gi)) new vm.Script(script);
for (const name of ['config.local.json','audio-sync-cache.json','probe-cache.json','vocal-telemetry.json','playback-telemetry.json']) {
  assert.ok(server.includes("join(dataDir, '" + name + "')"), name);
  assert.ok(!fs.existsSync(path.join(assets, name)), 'Private asset: ' + name);
}
assert.match(server, /hlsRetainedSeconds = 600;/);
assert.match(server, /syncSampleSeconds = 35;/);
assert.match(server, /syncAnalysisTimeoutMs = 75000;/);
assert.match(server, /highpass=f=300,lowpass=f=3000/);
assert.match(server, /process.once\('SIGTERM'/);
const code = server.slice(server.indexOf('function isolatedVocalConflict('), server.indexOf('async function syncPcm('));
const context = vm.createContext({ syncSampleSeconds: 35 });
vm.runInContext(code, context);
const consensus = (samples) => context.vocalConsensus(samples, 0, 200);
assert.equal(consensus([{start:0,lag:20},{start:100,lag:20}]).offset, 1);
assert.equal(consensus([{start:0,lag:0},{start:40,lag:0},{start:100,lag:20},{start:150,lag:20}]).incompatible, true);
assert.equal(consensus([{start:0,lag:20}]).offset, undefined);
const conflict = context.isolatedVocalConflict([{start:0,lag:20},{start:100,lag:20},{start:180,lag:40}], 0, 200);
assert.equal(context.resolveVocalTie(conflict,[20]).offset, 1);
assert.equal(context.resolveVocalTie(conflict,[40]).incompatible, true);
assert.equal(context.resolveVocalTie(conflict,[20,40]).offset, undefined);
console.log('Engine syntax, panel scripts, private paths, HLS and vocal consensus OK');

// Contract checks for the mobile 1.6.2 scheduler, without starting a listener.
const jobs = new Map();
const load = vm.createContext({
  playback: jobs, hlsReaders: new Set(), sessionIdle: 900000, vocalBlockedUntil: 0,
  activeProbes: 0, probeWaiters: new Set(), vodWorkers: 0, activeJobs: 1,
  maxStreams: () => 4, freemem: () => 1024 ** 3
});
for (const name of ['vocalConcurrency', 'displayedPairTTL', 'syncLifetime']) {
  const line = server.split('\n').find(row => row.startsWith('const ' + name + ' ='));
  assert.ok(line, name);
  vm.runInContext(line, load);
}
assert.equal(vm.runInContext('displayedPairTTL', load), 86400000);
assert.equal(vm.runInContext('syncLifetime', load), 60 * 86400000);
for (const name of ['hasActiveHls', 'vocalCapacity', 'compareVocalJobs', 'liveClock']) {
  const start = server.indexOf('function ' + name + '(');
  assert.ok(start >= 0, name);
  vm.runInContext(server.slice(start, server.indexOf('\n}', start) + 2), load);
}
assert.equal(load.liveClock({expires: 1}), undefined);
assert.equal(load.vocalCapacity(), 2);
const job = {started: true, lastPlaybackGetAt: Date.now(), ready: true, copyingVideo: true,
  stableSince: Date.now() - 20000, playedUntil: 15, seconds: 46, subtitleSource: {offset: 0}};
jobs.set('stream', job);
assert.equal(load.vocalCapacity(), 1);
job.ready = false;
assert.equal(load.vocalCapacity(), 0);
job.ready = true;
load.activeProbes = 1;
assert.equal(load.vocalCapacity(), 0);
const order = [{stage:'C'}, {stage:'B', richness:1}, {stage:'A', ultra:false},
  {stage:'B', richness:7}, {stage:'A', ultra:true}].sort(load.compareVocalJobs);
assert.deepEqual(order.map(x => x.richness || x.ultra || x.stage), [true, 'A', 7, 1, 'C']);
console.log('Android scheduling, HLS capacity and cache lifetimes OK');
