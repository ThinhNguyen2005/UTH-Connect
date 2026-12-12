#!/usr/bin/env node
import { spawnSync } from 'node:child_process';
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { join, relative, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

export const repoRoot = resolve(fileURLToPath(new URL('..', import.meta.url)));

function walkFiles(dir, extension, out = []) {
  if (!existsSync(dir)) return out;
  for (const entry of readdirSync(dir, { withFileTypes: true })) {
    const full = join(dir, entry.name);
    if (entry.isDirectory()) walkFiles(full, extension, out);
    else if (!extension || entry.name.endsWith(extension)) out.push(full);
  }
  return out;
}

function stripKotlinComments(source) {
  return source
    .replace(/\/\*[\s\S]*?\*\//g, '')
    .replace(/\/\/.*$/gm, '');
}

function relPath(base, file) {
  return relative(base, file).replace(/\\/g, '/');
}

export function checkArchitecture(rootDir = repoRoot) {
  const errors = [];
  const warnings = [];
  const androidBase = join(rootDir, 'app/src/main/java/com/giathinh/uthconnect');

  // 1. Android domain/ must not depend on Android, Compose, or Hilt/Dagger implementation packages.
  const domainFiles = walkFiles(join(androidBase, 'domain'), '.kt');
  for (const file of domainFiles) {
    const content = readFileSync(file, 'utf8');
    const lines = content.split(/\r?\n/);
    lines.forEach((line, idx) => {
      if (/^import\s+(androidx\.|android\.|dagger\.|javax\.hilt\.)/.test(line.trim())) {
        errors.push(`[Android domain boundary] ${relPath(rootDir, file)}:${idx + 1}: forbidden import "${line.trim()}"`);
      }
    });
  }

  // 2. Android core/ must not depend on domain, data, or presentation.
  const coreFiles = walkFiles(join(androidBase, 'core'), '.kt');
  for (const file of coreFiles) {
    const content = readFileSync(file, 'utf8');
    content.split(/\r?\n/).forEach((line, idx) => {
      if (/^import\s+com\.giathinh\.uthconnect\.(domain|data|presentation)\./.test(line.trim())) {
        errors.push(`[Android core boundary] ${relPath(rootDir, file)}:${idx + 1}: forbidden import "${line.trim()}"`);
      }
    });
  }

  // 3. Android ViewModels must not import Context, ConnectivityManager, Compose, Coil, or Hilt ApplicationContext.
  const presentationFiles = walkFiles(join(androidBase, 'presentation'), '.kt');
  for (const file of presentationFiles) {
    const name = relPath(rootDir, file);
    const content = readFileSync(file, 'utf8');
    const lines = content.split(/\r?\n/);

    if (name.endsWith('ViewModel.kt')) {
      lines.forEach((line, idx) => {
        const trimmed = line.trim();
        if (/^import\s+(android\.content\.Context|android\.net\.ConnectivityManager|dagger\.hilt\.android\.qualifiers\.ApplicationContext|androidx\.compose\.|coil3\.)/.test(trimmed)) {
          errors.push(`[Android ViewModel boundary] ${name}:${idx + 1}: forbidden platform/UI import "${trimmed}"`);
        }
      });
    }

    if (name.includes('Screen') && name.endsWith('.kt')) {
      const code = stripKotlinComments(content);
      if (/\bhiltViewModel\s*\(/.test(code)) {
        errors.push(`[Android Screen boundary] ${name}: Screen must not call hiltViewModel() directly`);
      }
    }
  }

  // 4. Android UI tokens: disallow non-zero .dp, Color(0x, and .sp literals outside theme token files.
  const tokenAllowList = new Set([
    'app/src/main/java/com/giathinh/uthconnect/core/designsystem/theme/Dimens.kt',
    'app/src/main/java/com/giathinh/uthconnect/core/designsystem/theme/Color.kt',
    'app/src/main/java/com/giathinh/uthconnect/core/designsystem/theme/Type.kt',
  ]);
  for (const file of walkFiles(androidBase, '.kt')) {
    const rel = relPath(rootDir, file);
    if (tokenAllowList.has(rel)) continue;
    const stripped = stripKotlinComments(readFileSync(file, 'utf8'));
    stripped.split(/\r?\n/).forEach((line, idx) => {
      if (/\b(?:[1-9]\d*(?:\.\d+)?|0\.\d+)\.dp\b/.test(line) || /\bColor\s*\(\s*0x/.test(line) || /\b\d+(?:\.\d+)?\.sp\b/.test(line)) {
        errors.push(`[Android design token] ${rel}:${idx + 1}: literal UI dimension/color/font size outside token files: "${line.trim()}"`);
      }
    });
  }

  // 5. Android strings.xml vi/en parity check.
  const viStringsPath = join(rootDir, 'app/src/main/res/values/strings.xml');
  const enStringsPath = join(rootDir, 'app/src/main/res/values-en/strings.xml');
  if (existsSync(viStringsPath) && existsSync(enStringsPath)) {
    const extractKeys = (xml, skipUntranslatable) => {
      const keys = new Set();
      for (const match of xml.matchAll(/<string\s+name="([^"]+)"([^>]*)>/g)) {
        if (skipUntranslatable && /translatable\s*=\s*"false"/.test(match[2])) continue;
        keys.add(match[1]);
      }
      return keys;
    };
    const viKeys = extractKeys(readFileSync(viStringsPath, 'utf8'), true);
    const enKeys = extractKeys(readFileSync(enStringsPath, 'utf8'), false);
    const missingInEn = [...viKeys].filter((k) => !enKeys.has(k));
    const extraInEn = [...enKeys].filter((k) => !viKeys.has(k));
    if (missingInEn.length) {
      errors.push(`[Android i18n parity] Missing in values-en/strings.xml: ${missingInEn.join(', ')}`);
    }
    if (extraInEn.length) {
      errors.push(`[Android i18n parity] Extra keys in values-en/strings.xml: ${extraInEn.join(', ')}`);
    }
  }

  // 6. Web compliance guards for remediated components.
  const adminLayoutPath = join(rootDir, 'web/src/components/layout/AdminLayout.tsx');
  if (existsSync(adminLayoutPath)) {
    const adminLayoutSrc = readFileSync(adminLayoutPath, 'utf8');
    if (adminLayoutSrc.includes('Bảo mật RLS Cấp cao') || adminLayoutSrc.includes('được ghi log và kiểm soát bằng Supabase RLS')) {
      errors.push('[Web security notice] AdminLayout.tsx must not display unverified RLS/audit-log claims');
    }
    if (/\btext-slate-400\b/.test(adminLayoutSrc)) {
      errors.push('[Web contrast] AdminLayout.tsx must not use low-contrast text-slate-400');
    }
  }

  const adminUsersPath = join(rootDir, 'web/src/app/admin/users/page.tsx');
  if (existsSync(adminUsersPath)) {
    const adminUsersSrc = readFileSync(adminUsersPath, 'utf8');
    if (/\b(?:placeholder:)?text-slate-400\b/.test(adminUsersSrc)) {
      errors.push('[Web contrast] web/src/app/admin/users/page.tsx must not use low-contrast slate-400 text');
    }
    if (!adminUsersSrc.includes('fetchAdminUsersPage')) {
      errors.push('[Web pagination] web/src/app/admin/users/page.tsx must load paginated users via fetchAdminUsersPage');
    }
  }

  // 7. Documentation consistency.
  const requiredDocs = [
    'docs/CODING_STANDARDS.md',
    'docs/Design.md',
    'docs/Design-system.md',
    'docs/UI-UX.md',
    'docs/web/ANTI_AI_DESIGN_SYSTEM.md',
  ];
  for (const doc of requiredDocs) {
    const full = join(rootDir, doc);
    if (!existsSync(full) || readFileSync(full, 'utf8').trim().length === 0) {
      errors.push(`[Docs consistency] Missing or empty authoritative doc: ${doc}`);
    }
  }
  const designSystemPath = join(rootDir, 'docs/Design-system.md');
  if (existsSync(designSystemPath)) {
    const ds = readFileSync(designSystemPath, 'utf8');
    for (const tokenName of ['HomeEventCardWidth', 'HomeHousingCardWidth', 'HomeBookCardWidth', 'HomeLostFoundCardWidth']) {
      if (!ds.includes(tokenName)) {
        errors.push(`[Docs consistency] docs/Design-system.md is missing token documentation for ${tokenName}`);
      }
    }
  }

  // 8. Secret hygiene check on tracked repository files.
  const gitFilesResult = spawnSync('git', ['ls-files', '-z'], { cwd: rootDir, encoding: 'utf8', windowsHide: true });
  if (gitFilesResult.status === 0 && gitFilesResult.stdout) {
    const trackedFiles = gitFilesResult.stdout.split('\0').filter(Boolean);
    const secretExcludes = new Set([
      'scripts/architecture-check.mjs',
      'scripts/architecture-check.test.mjs',
      'scripts/docs/validate_docs.py',
    ]);
    const secretPatterns = [
      { label: 'Supabase secret key (sb_secret_)', regex: /sb_secret_[A-Za-z0-9_-]{8,}/ },
      { label: 'Private key block', regex: /-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----\s+[A-Za-z0-9+/=]{20,}/ },
    ];
    for (const file of trackedFiles) {
      if (secretExcludes.has(file)) continue;
      if (!/\.(kt|kts|ts|tsx|js|mjs|cjs|json|yml|yaml|sql|py|env|md)$/i.test(file)) continue;
      const full = join(rootDir, file);
      if (!existsSync(full)) continue;
      const content = readFileSync(full, 'utf8');
      for (const { label, regex } of secretPatterns) {
        if (regex.test(content)) {
          errors.push(`[Secret scan] ${file}: detected ${label}`);
        }
      }
    }
  } else {
    warnings.push('git ls-files unavailable; skipped tracked-file secret scan.');
  }

  return { errors, warnings };
}

function main() {
  const { errors, warnings } = checkArchitecture(repoRoot);
  for (const warning of warnings) {
    console.warn(`WARN: ${warning}`);
  }
  if (errors.length > 0) {
    console.error(`FAIL: ${errors.length} architectural/compliance violation(s) found:`);
    for (const err of errors) {
      console.error(`  - ${err}`);
    }
    process.exitCode = 1;
    return;
  }
  console.log('PASS: All architecture, token, i18n, docs, and secret hygiene checks passed.');
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.cwd(), process.argv[1])).href) {
  main();
}
