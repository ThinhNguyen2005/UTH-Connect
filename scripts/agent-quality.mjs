#!/usr/bin/env node
import { spawnSync } from 'node:child_process';
import { lstatSync, readFileSync, readdirSync } from 'node:fs';
import { dirname, extname, isAbsolute, join, relative, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

export const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const sourceExtensions = new Set(['.kt', '.kts', '.java', '.js', '.jsx', '.mjs', '.cjs', '.ts', '.tsx', '.py', '.go', '.swift', '.rs', '.cs', '.sql', '.sh', '.bash']);

function run(command, args, cwd, { shell = false } = {}) {
  console.log(`\n> ${command} ${args.join(' ')}`);
  const result = spawnSync(command, args, { cwd, stdio: 'inherit', shell, windowsHide: true });
  if (result.error) throw result.error;
  if (result.status !== 0) {
    const error = new Error(`${command} exited with ${result.status ?? result.signal}`);
    error.exitCode = result.status ?? 1;
    throw error;
  }
}

export function verify(scope = 'all') {
  if (!['all', 'android', 'web'].includes(scope)) throw new Error('Phạm vi hợp lệ: all, android, web');
  if (scope === 'all' || scope === 'android') {
    const windows = process.platform === 'win32';
    run(windows ? 'gradlew.bat' : './gradlew', ['detekt', 'spotlessCheck', ':app:testDebugUnitTest', ':app:assembleDebug'], root, { shell: windows });
  }
  if (scope === 'all' || scope === 'web') {
    const web = join(root, 'web');
    const windows = process.platform === 'win32';
    run(windows ? 'npx.cmd' : 'npx', ['tsc', '--noEmit'], web, { shell: windows });
    run(windows ? 'npm.cmd' : 'npm', ['run', 'lint'], web, { shell: windows });
    const tests = readdirSync(web).filter(name => /^.+\.test\.[cm]?js$/.test(name)).sort();
    if (tests.length) run('node', ['--test', ...tests.map(name => join(web, name))], web);
  }
}

function git(rootDir, args) {
  const result = spawnSync('git', args, { cwd: rootDir, encoding: 'utf8', windowsHide: true });
  if (result.error) throw result.error;
  if (result.status !== 0) throw new Error((result.stderr || `git ${args[0]} failed`).trim());
  return result.stdout;
}

export function dslop(base = root) {
  let mergeBase;
  try { mergeBase = git(base, ['merge-base', 'main', 'HEAD']).trim(); }
  catch { throw new Error('Không tìm thấy merge-base của main và HEAD; kiểm tra nhánh main, lịch sử Git và working directory.'); }
  if (!mergeBase) throw new Error('Không tìm thấy merge-base của main và HEAD; kiểm tra nhánh main và lịch sử Git.');
  const changed = git(base, ['diff', '--name-only', '-z', '--diff-filter=ACMR', mergeBase, '--']).split('\0').filter(Boolean);
  const untracked = git(base, ['ls-files', '--others', '--exclude-standard', '-z']).split('\0').filter(Boolean);
  const files = [...new Set([...changed, ...untracked])].filter(file => sourceExtensions.has(extname(file).toLowerCase()));
  const signals = [];
  for (const file of files) {
    const absolute = resolve(base, file);
    const resolvedRoot = resolve(base);
    const rel = relative(resolvedRoot, absolute);
    if (rel.startsWith('..') || isAbsolute(rel)) continue;
    let fileInfo;
    try { fileInfo = lstatSync(absolute); }
    catch (error) {
      if (error.code === 'ENOENT') continue;
      throw new Error(`Không thể đọc metadata ${file}: ${error.message}`);
    }
    if (!fileInfo.isFile()) continue;
    let content;
    try { content = readFileSync(absolute, 'utf8'); }
    catch (error) { throw new Error(`Không thể đọc ${file}: ${error.message}`); }
    const lines = content.split(/\r?\n/);
    const diff = git(base, ['--literal-pathspecs', 'diff', '--no-ext-diff', '--unified=0', '--no-color', mergeBase, '--', file]);
    let currentLine = null;
    const changedLines = new Set();
    for (const line of diff.split(/\r?\n/)) {
      const hunk = /^@@ -\d+(?:,\d+)? \+(\d+)(?:,\d+)? @@/.exec(line);
      if (hunk) { currentLine = Number(hunk[1]); continue; }
      if (currentLine === null) continue;
      if (line.startsWith('+')) { changedLines.add(currentLine); currentLine++; }
      else if (!line.startsWith('-') && !line.startsWith('\\')) currentLine++;
    }
    if (untracked.includes(file)) lines.forEach((_, index) => changedLines.add(index + 1));
    let braceDepth = 0;
    lines.forEach((line, index) => {
      const code = line.trim();
      const lineNumber = index + 1;
      if (changedLines.has(lineNumber) && /^(?:\/\/|\/\*|\*|#|<!--|--\s)/.test(code)) signals.push(`${file}:${lineNumber}: comment changed; verify it still explains current behavior.`);
      if (changedLines.has(lineNumber) && /\b(?:catch|exception\s+when)\b/i.test(code)) signals.push(`${file}:${lineNumber}: catch changed; check cancellation, cleanup, and surfaced errors.`);
      if (changedLines.has(lineNumber) && /\b(?:if|else\s+if|when|for|while|catch)\b/.test(line) && braceDepth >= 4) {
        signals.push(`${file}:${index + 1}: branch is nested ${braceDepth} brace levels; check whether control flow can be flattened.`);
      }
      braceDepth += (line.match(/{/g) || []).length - (line.match(/}/g) || []).length;
    });
    const lineCount = lines.length - (content.endsWith('\n') ? 1 : 0);
    if (lineCount > 300) signals.push(`${file}:1: changed file has ${lineCount} lines; inspect for unnecessary scope or long methods.`);
  }
  console.log(`dslop: ${files.length} changed source file(s) since merge-base ${mergeBase.slice(0, 8)} (commits, index, worktree, untracked).`);
  if (!signals.length) console.log('No heuristic review signals found. Manually review the branch diff, failure paths, and long files, then run relevant verification.');
  else {
    for (const signal of [...new Set(signals)]) console.log(`- ${signal}`);
    console.log('Review each signal manually; this heuristic does not judge correctness. Run relevant verification after cleanup.');
  }
  return signals;
}

export async function smoke(url = 'http://localhost:3000') {
  const base = new URL(url);
  const localHosts = new Set(['localhost', '127.0.0.1', '[::1]', '::1']);
  if (!['http:', 'https:'].includes(base.protocol) || base.username || base.password || !localHosts.has(base.hostname.toLowerCase())) {
    throw new Error('Smoke chỉ chấp nhận URL HTTP/HTTPS loopback (localhost, 127.0.0.1 hoặc ::1).');
  }
  for (const [path, expected] of [['/login', 200], ['/admin', 307]]) {
    const response = await fetch(new URL(path, base), { redirect: 'manual', signal: AbortSignal.timeout(30000) });
    const location = response.headers.get('location') || '';
    const target = location ? new URL(location, base) : null;
    if (response.status !== expected || (path === '/admin' && (!target || target.origin !== base.origin || target.pathname !== '/login'))) {
      throw new Error(`${path}: cần HTTP ${expected}${path === '/admin' ? ' chuyển cùng origin tới /login' : ''}, nhận ${response.status}${location ? ` (${location})` : ''}`);
    }
    console.log(`OK ${path}: HTTP ${response.status}${location ? ` -> ${location}` : ''}`);
  }
}

async function main(args) {
  const [command, mode, url] = args;
  if (command === 'verify' && mode === 'smoke' && args.length <= 3) await smoke(url || 'http://localhost:3000');
  else if (command === 'verify' && (mode === undefined || ['all', 'android', 'web'].includes(mode)) && args.length <= 2) verify(mode || 'all');
  else if (command === 'dslop' && args.length === 1) dslop();
  else throw new Error('Dùng: node scripts/agent-quality.mjs verify [all|android|web] | verify smoke [http://localhost:3000] | dslop');
}

if (process.argv[1] && import.meta.url === pathToFileURL(isAbsolute(process.argv[1]) ? process.argv[1] : resolve(process.cwd(), process.argv[1])).href) {
  main(process.argv.slice(2)).catch(error => { console.error(`Lỗi: ${error.message}`); process.exitCode = error.exitCode ?? 1; });
}
