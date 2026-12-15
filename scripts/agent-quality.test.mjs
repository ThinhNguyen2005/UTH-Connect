import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { chmodSync, copyFileSync, mkdtempSync, mkdirSync, rmSync, writeFileSync } from 'node:fs';
import os from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { once } from 'node:events';
import { createServer } from 'node:http';
import test from 'node:test';
import { dslop, smoke } from './agent-quality.mjs';

function repo(t) {
  const dir = mkdtempSync(join(os.tmpdir(), 'uth quality '));
  const git = (...args) => {
    const result = spawnSync('git', args, { cwd: dir, encoding: 'utf8' });
    assert.equal(result.status, 0, result.stderr);
    return result.stdout.trim();
  };
  git('init', '-b', 'main'); git('config', 'user.email', 'test@example.com'); git('config', 'user.name', 'Test');
  writeFileSync(join(dir, 'base.js'), 'export const base = true;\n'); git('add', '.'); git('commit', '-m', 'base');
  t.after(() => rmSync(dir, { recursive: true, force: true }));
  return { dir, git };
}

test('dslop sees committed branch, staged, unstaged, untracked and paths with spaces', t => {
  const { dir, git } = repo(t);
  git('switch', '-c', 'feature');
  writeFileSync(join(dir, 'branch.js'), '// branch commit\nexport const branch = true;\n'); git('add', '.'); git('commit', '-m', 'branch');
  git('switch', 'main');
  writeFileSync(join(dir, 'main-only.js'), '// main-only change\n'); git('add', '.'); git('commit', '-m', 'diverge main');
  git('switch', 'feature');
  mkdirSync(join(dir, 'folder space'));
  writeFileSync(join(dir, 'folder space', 'staged.ts'), '// staged change\n'); git('add', '.');
  writeFileSync(join(dir, 'base.js'), '// unstaged change\n');
  writeFileSync(join(dir, 'new file.test.mjs'), '// untracked change\n');
  const signals = dslop(dir);
  assert.deepEqual(signals, [
    'base.js:1: comment changed; verify it still explains current behavior.',
    'branch.js:1: comment changed; verify it still explains current behavior.',
    'folder space/staged.ts:1: comment changed; verify it still explains current behavior.',
    'new file.test.mjs:1: comment changed; verify it still explains current behavior.',
  ]);
  assert.ok(!signals.some(signal => signal.includes('main-only')));
});

test('dslop reports changed comment, catch, nested branch, and long file', t => {
  const { dir, git } = repo(t);
  git('switch', '-c', 'feature');
  const body = `// Review this behavior
export function check(value: boolean) {
  try {
    if (value) {
      if (value) {
        if (value) {
          if (value) {
            return true;
          }
        }
      }
    }
  } catch {
    return false;
  }
  return false;
}
`;
  writeFileSync(join(dir, 'review.ts'), body);
  writeFileSync(join(dir, 'long.js'), `${Array.from({ length: 300 }, () => '').join('\n')}\n`);
  writeFileSync(join(dir, 'too-long.js'), `${Array.from({ length: 301 }, () => '').join('\n')}\n`);
  const signals = dslop(dir);
  assert.ok(signals.some(x => x.includes('comment changed')));
  assert.ok(signals.some(x => x.includes('review.ts:13: catch changed')));
  assert.ok(signals.some(x => x.includes('nested')));
  assert.ok(signals.some(x => x.includes('too-long.js:1: changed file has 301 lines')));
  assert.ok(!signals.some(x => x.startsWith('long.js:1: changed file')));
});

test('dslop preserves line numbers for plus-prefixed lines and matches bracketed Git paths literally', t => {
  const { dir, git } = repo(t);
  const route = join(dir, 'web', 'src', 'app', 'admin', '[id]');
  const sibling = join(dir, 'web', 'src', 'app', 'admin', 'i');
  mkdirSync(route, { recursive: true }); mkdirSync(sibling, { recursive: true });
  writeFileSync(join(route, 'page.tsx'), 'const counter = 0;\nexport { counter };\n');
  writeFileSync(join(sibling, 'page.tsx'), 'const sibling = true;\n');
  git('add', '.'); git('commit', '-m', 'routes'); git('switch', '-c', 'feature');
  writeFileSync(join(route, 'page.tsx'), 'const counter = 0;\n++counter;\n// changed route\nexport { counter };\n');
  writeFileSync(join(sibling, 'page.tsx'), 'const sibling = true;\n');
  const signals = dslop(dir);
  assert.deepEqual(signals, ['web/src/app/admin/[id]/page.tsx:3: comment changed; verify it still explains current behavior.']);
});

test('dslop explains missing main base', t => {
  const { dir, git } = repo(t);
  git('checkout', '--detach');
  git('branch', '-D', 'main');
  assert.throws(() => dslop(dir), /merge-base/);
});

test('verify preserves the real child exit code through the CLI', () => {
  const dir = mkdtempSync(join(os.tmpdir(), 'uth verify '));
  try {
    const scripts = join(dir, 'scripts');
    mkdirSync(scripts);
    copyFileSync(fileURLToPath(new URL('./agent-quality.mjs', import.meta.url)), join(scripts, 'agent-quality.mjs'));
    const windows = process.platform === 'win32';
    const gradle = join(dir, windows ? 'gradlew.bat' : 'gradlew');
    writeFileSync(gradle, windows ? '@echo off\r\nexit /b 9\r\n' : '#!/bin/sh\nexit 9\n');
    if (!windows) chmodSync(gradle, 0o755);
    const result = spawnSync(process.execPath, [join(scripts, 'agent-quality.mjs'), 'verify', 'android'], { cwd: dir, encoding: 'utf8' });
    assert.equal(result.status, 9, result.stderr);
  } finally { rmSync(dir, { recursive: true, force: true }); }
});

test('CLI rejects unknown scopes and extra arguments', () => {
  const cli = fileURLToPath(new URL('./agent-quality.mjs', import.meta.url));
  for (const args of [['verify', 'nope'], ['verify', 'smoke', 'http://localhost:3000', 'extra'], ['dslop', 'extra']]) {
    const result = spawnSync(process.execPath, [cli, ...args], { encoding: 'utf8' });
    assert.equal(result.status, 1);
    assert.match(result.stderr, /Dùng:/);
  }
});

test('smoke validates login and unauthenticated admin redirect', async () => {
  const server = createServer((req, res) => {
    if (req.url === '/login') { res.writeHead(200); res.end('login'); }
    else { res.writeHead(307, { location: '/login' }); res.end(); }
  }).listen(0, '127.0.0.1');
  await once(server, 'listening');
  try { await smoke(`http://127.0.0.1:${server.address().port}`); }
  finally { server.close(); await once(server, 'close'); }
});

test('smoke fails for wrong login status', async () => {
  const server = createServer((_req, res) => { res.writeHead(500); res.end(); }).listen(0, '127.0.0.1');
  await once(server, 'listening');
  try { await assert.rejects(smoke(`http://127.0.0.1:${server.address().port}`), /cần HTTP 200/); }
  finally { server.close(); await once(server, 'close'); }
});

test('smoke rejects non-loopback URLs and off-origin redirects', async () => {
  await assert.rejects(smoke('https://example.com'), /loopback/);
  const server = createServer((req, res) => {
    if (req.url === '/login') { res.writeHead(200); res.end(); }
    else { res.writeHead(307, { location: 'https://example.com/login' }); res.end(); }
  }).listen(0, '127.0.0.1');
  await once(server, 'listening');
  try { await assert.rejects(smoke(`http://127.0.0.1:${server.address().port}`), /cùng origin/); }
  finally { server.close(); await once(server, 'close'); }
});
