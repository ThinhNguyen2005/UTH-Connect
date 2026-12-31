#!/usr/bin/env bash
# Shared disposable Supabase bootstrap. Never run with hosted credentials.
set -euo pipefail
umask 077
test ! -d supabase/.temp
test ! -f .env
test ! -f supabase/functions/.env
test -z "${SUPABASE_ACCESS_TOKEN:-}${GROQ_API_KEY:-}${OPENAI_API_KEY:-}${VIETTEL_AI_API_KEY:-}"
command -v psql >/dev/null
docker version --format '{{.Server.Version}}'
npm install --prefix "$RUNNER_TEMP/buddy-cli" --no-audit --no-fund supabase@3.8.0 > "$RUNNER_TEMP/buddy-install.log" 2>&1
cli="$RUNNER_TEMP/buddy-cli/node_modules/.bin/supabase"
"$cli" --version
printf 'project_id = "buddy-regulation-qa"\n\n[auth]\nsigning_keys_path = "./signing_keys.json"\njwt_issuer = "http://kong:8000/auth/v1"\n\n' | cat - supabase/config.toml > "$RUNNER_TEMP/buddy-config.toml"
cp "$RUNNER_TEMP/buddy-config.toml" supabase/config.toml
"$cli" gen signing-key --algorithm ES256 --append > "$RUNNER_TEMP/buddy-signing.log" 2>&1
# CLI v3.8.0 supplies SUPABASE_URL=http://kong:8000 to the local function.
# Local Auth must issue tokens with that same issuer; JWKS and JWT verification stay enabled.
# Never commit or print the private key. This local Auth instance issues
# real user tokens with the asymmetric algorithm required by @supabase/server.
node -e 'const j=require("./supabase/signing_keys.json");if(!Array.isArray(j)||!j.some(k=>k.alg==="ES256"&&k.kty==="EC"&&typeof k.d==="string"))process.exit(1);console.log("Ephemeral ES256 signing key configured")'

# The historical repository has duplicate migration versions. Supabase CLI's
# fresh-history table rejects duplicates. Only in this disposable checkout,
# retain all SQL bytes and lexicographic order, disambiguate versions, and
# explicitly log the mapping. Do not rename any tracked product migration.
python3 - <<'PYCODE'
from pathlib import Path
import hashlib, shutil, tempfile
root = Path('supabase/migrations')
files = sorted(root.glob('*.sql'))
assert files
old = [(p.name, hashlib.sha256(p.read_bytes()).hexdigest()) for p in files]
last = -1
mapping = []
with tempfile.TemporaryDirectory() as tmp:
    for p in files:
        prefix, suffix = p.name.split('_', 1)
        assert len(prefix) == 14 and prefix.isdigit()
        v = max(int(prefix), last + 1)
        out = f'{v:014d}_{suffix}'
        last = v
        mapping.append((p.name, out))
        shutil.move(p, Path(tmp) / out)
    for p in sorted(Path(tmp).glob('*.sql')):
        shutil.move(p, root / p.name)
assert len(list(root.glob('*.sql'))) == len(old)
new = sorted(root.glob('*.sql'))
assert [hashlib.sha256(p.read_bytes()).hexdigest() for p in new] == [digest for _, digest in old]
assert len({p.name.split('_',1)[0] for p in new}) == len(new)
for source, target in mapping:
    if source != target:
        print(f'LOCAL-ONLY duplicate migration mapping: {source} -> {target}')
print(f'{len(new)} SQL migration files; all bytes and relative order unchanged.')
PYCODE
# Fresh schema lacks this historical live-only maintenance helper.
# The guarded ALTER/REVOKE still run when the helper exists; no bypass of
# permissions on any actual function. Apply to disposable copy only.
python3 - <<'PYCODE'
from pathlib import Path
p = Path('supabase/migrations/20261208000000_harden_trigger_search_path_and_anon_exec.sql')
original = p.read_text()
old = "alter function app.cleanup_user_roles() set search_path = '';\nrevoke all on function app.cleanup_user_roles() from public, anon, authenticated;"
new = "do $local_qa$ begin\n  if to_regprocedure('app.cleanup_user_roles()') is not null then\n    " + old.replace("\n", "\n    ") + "\n  end if;\nend; $local_qa$;"
assert original.count(old) == 1
p.write_text(original.replace(old, new))
print('LOCAL-ONLY compatibility: conditional hardening of optional app.cleanup_user_roles() (missing in clean migration history).')
PYCODE
if ! "$cli" start --exclude studio,imgproxy,logflare,vector,supavisor > "$RUNNER_TEMP/buddy-start.log" 2>&1; then
  grep -E 'Applying migration|SQLSTATE|ERROR:' "$RUNNER_TEMP/buddy-start.log" | tail -15 | cut -c1-180 || true
  echo "::error::Supabase local bootstrap failed; no integration tests ran."
  exit 1
fi
"$cli" status -o json > "$RUNNER_TEMP/buddy-status.json" 2>/dev/null
echo "Local bootstrap completed; no hosted credentials or links."
