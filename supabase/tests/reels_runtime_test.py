"""Isolated PostgreSQL contract tests. No production connection or credentials.
Requires a dedicated local PostgreSQL cluster on 127.0.0.1:55439.
Auth UID/profiles fixtures replace GoTrue; is_admin matches the repository policy.
Each run creates a new database and retains it for inspection.
"""
import concurrent.futures
import json
import os
import shutil
import subprocess
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PSQL = os.environ.get("REELS_TEST_PSQL") or shutil.which("psql")
if not PSQL:
    raise SystemExit("PostgreSQL client 'psql' was not found; install it or set REELS_TEST_PSQL.")
DATABASE = "uth_reels_audit_" + str(int(time.time()))
RESULTS = []

def sql(statement, database=DATABASE, ok=True):
    result = subprocess.run([str(PSQL), "-h", "127.0.0.1", "-p", "55439", "-U", "postgres", "-d", database,
                             "-X", "-qAt", "-v", "ON_ERROR_STOP=1"], input=statement, text=True,
                            encoding="utf-8", capture_output=True, timeout=40)
    if ok and result.returncode:
        raise AssertionError(result.stderr)
    if not ok:
        assert result.returncode != 0, "Expected rejection: " + statement
    return result.stdout.strip()

def check(name, action):
    try:
        action()
        RESULTS.append({"test": name, "status": "PASS"})
    except Exception as error:
        RESULTS.append({"test": name, "status": "FAIL", "error": str(error)})
    print(json.dumps(RESULTS[-1], ensure_ascii=False), flush=True)

def equal(actual, expected):
    assert actual == expected, (actual, expected)

USERS = {role: f"aaaaaaaa-aaaa-aaaa-aaaa-{i:012d}" for i, role in enumerate(["student", "lecturer", "organizer", "admin", "other"], 1)}
REEL = "11111111-1111-1111-1111-111111111111"
DRAFT = "22222222-2222-2222-2222-222222222222"

def as_user(role, statement, ok=True):
    uid = USERS[role]
    return sql(f"set role authenticated; set request.jwt.claim.sub = '{uid}'; " + statement, ok=ok)

def toggle(role="student"):
    return json.loads(as_user(role, f"select public.toggle_reel_like('{REEL}');"))

data_directory = sql("show data_directory;", database="postgres").replace("\\", "/")
assert data_directory.endswith("/.android-reels/pg-audit"), "Refusing a cluster that is not the dedicated Reels audit fixture"
sql(f'create database {DATABASE};', database="postgres")
sql("""
do $$ begin if not exists (select 1 from pg_roles where rolname='authenticated') then create role authenticated nologin; end if;
if not exists (select 1 from pg_roles where rolname='anon') then create role anon nologin; end if; end $$;
create schema auth;
create function auth.uid() returns uuid language sql stable as
$$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
grant usage on schema auth, public to authenticated, anon;
create type public.user_role as enum ('student','lecturer','organizer','admin');
create table public.profiles(id uuid primary key, role public.user_role not null);
create function public.is_admin() returns boolean language sql stable security definer set search_path='' as
$$ select exists(select 1 from public.profiles p where p.id=(select auth.uid()) and p.role::text='admin') $$;
revoke all on function public.is_admin() from public;
grant execute on function public.is_admin() to authenticated;
""")
for role, uid in USERS.items():
    sql(f"insert into public.profiles values ('{uid}', '{'student' if role == 'other' else role}');")
migration = (ROOT / "supabase/migrations/20261206000000_reels_demo.sql").read_text(encoding="utf-8")
optional_metadata_migration = (ROOT / "supabase/migrations/20261208230000_reels_optional_metadata.sql").read_text(
    encoding="utf-8",
)
seed = (ROOT / "supabase/seeds/reels_demo.sql").read_text(encoding="utf-8")
check("01 fresh migration", lambda: (sql(migration), sql(optional_metadata_migration)))
check("02 migration replay", lambda: (sql(migration), sql(optional_metadata_migration)))
check("03 invalid YouTube ID", lambda: sql("insert into reels_videos(youtube_video_id,title) values ('javascript:1','bad');", ok=False))
def seed_twice():
    sql(seed); sql(seed)
    equal(sql("select count(*) from reels_videos;"), "4")
check("04 idempotent seed", seed_twice)
sql(f"update reels_videos set is_published = (id = '{REEL}');")
check("05 published visible", lambda: equal(as_user("student", "select count(*) from reels_videos;"), "1"))
check("06 draft hidden", lambda: equal(as_user("student", f"select count(*) from reels_videos where id='{DRAFT}';"), "0"))
for role in ["student", "lecturer", "organizer"]:
    def management_denied(role=role):
        as_user(role, "insert into reels_videos(youtube_video_id,title) values ('abcdefghijk','blocked');", ok=False)
        equal(as_user(role, f"with x as (update reels_videos set is_published=true where id='{DRAFT}' returning id) select count(*) from x;"), "0")
        equal(as_user(role, f"with x as (delete from reels_videos where id='{REEL}' returning id) select count(*) from x;"), "0")
    check(f"07-09 {role} management denied", management_denied)
def admin_management():
    as_user("admin", "insert into reels_videos(youtube_video_id,title,author_name) values ('abcdefghijk','Admin draft','Original');")
    as_user("admin", "update reels_videos set author_name='Changed', sort_order=7, is_published=true where youtube_video_id='abcdefghijk';")
    equal(as_user("admin", "select author_label from reels_videos where youtube_video_id='abcdefghijk';"), "Changed")
    as_user("admin", "delete from reels_videos where youtube_video_id='abcdefghijk';")
check("10 admin CRUD and generated author label", admin_management)
check("11 anon read denied (approved current auth gate)", lambda: sql("set role anon; select * from reels_videos;", ok=False))
check("12 like result", lambda: equal(toggle(), {"is_liked": True, "like_count": 1}))
check("13 unlike result", lambda: equal(toggle(), {"is_liked": False, "like_count": 0}))
def unauthorized():
    sql(f"set role anon; select toggle_reel_like('{REEL}');", ok=False)
    sql(f"set role authenticated; select toggle_reel_like('{REEL}');", ok=False)
    as_user("student", f"select toggle_reel_like('{DRAFT}');", ok=False)
check("14 unauthorized and draft RPC denied", unauthorized)
def ownership():
    toggle()
    equal(as_user("other", "select count(*) from reels_likes;"), "0")
    equal(as_user("student", "select count(*) from reels_likes;"), "1")
    as_user("other", f"insert into reels_likes values ('{REEL}','{USERS['student']}',now());", ok=False)
    as_user("other", "delete from reels_likes;", ok=False)
    toggle()
check("15 like ownership and forgery denied", ownership)
def counter_denied():
    for role in ["student", "lecturer", "organizer", "admin"]:
        as_user(role, "update reels_videos set like_count=100;", ok=False)
check("16 direct counter write denied including admin", counter_denied)
def concurrent_toggles():
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        list(pool.map(lambda i: toggle("student" if i % 2 else "other"), range(40)))
    equal(sql("select count(*) from reels_likes;"), "0")
    equal(sql(f"select like_count from reels_videos where id='{REEL}';"), "0")
check("17 40 concurrent toggles on two users", concurrent_toggles)
check("18 counter agrees with rows", lambda: equal(sql("select count(*) from reels_videos v where like_count <> (select count(*) from reels_likes l where l.reel_id=v.id);"), "0"))
def rollback():
    as_user("student", f"begin; select toggle_reel_like('{REEL}'); rollback;")
    equal(sql(f"select like_count from reels_videos where id='{REEL}';"), "0")
    equal(sql("select count(*) from reels_likes;"), "0")
check("19 transaction rollback", rollback)
def cascade():
    toggle("other")
    sql(f"delete from profiles where id='{USERS['other']}';")
    equal(sql(f"select like_count from reels_videos where id='{REEL}';"), "0")
check("20 profile cascade updates count once", cascade)
check("21 negative count constraint", lambda: sql("update reels_videos set like_count=-1;", ok=False))
def duplicate_and_fk():
    toggle()
    sql(f"insert into reels_likes(reel_id,user_id) values ('{REEL}','{USERS['student']}');", ok=False)
    sql(f"insert into reels_likes(reel_id,user_id) values ('{REEL}','bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb');", ok=False)
check("22 duplicate likes and orphan rejected", duplicate_and_fk)
output = Path(os.environ.get("REELS_TEST_OUTPUT", str(ROOT / "docs/qa/REELS/2026-11-29/logs/sql-results.json")))
output.parent.mkdir(parents=True, exist_ok=True)
output.write_text(json.dumps({"database": DATABASE, "scope": "PostgreSQL isolated auth/profile contract fixture; not full Supabase integration", "results": RESULTS}, indent=2), encoding="utf-8")
raise SystemExit(any(item["status"] != "PASS" for item in RESULTS))
