"""Windows external load test; Python 3 standard library only."""
from contextlib import closing
import argparse, hashlib, pathlib, random, sqlite3, subprocess, time, json, tempfile, shutil, uuid
ADB = r"C:\platform-tools\adb.exe"
PKG = "com.shabydevelop.lifetrack"
DB = "databases/lifetrack.db"
ROOT = pathlib.Path.home() / "LifeTrack-load-test"
def adb(*args, data=None):
    return subprocess.run([ADB, *args], input=data, stdout=subprocess.PIPE, check=True).stdout
def run(*args):
    return adb("shell", "run-as", PKG, *args)
def read(path):
    return adb("exec-out", "run-as", PKG, "cat", path)
def stop():
    adb("shell", "am", "force-stop", PKG)
def digest(data):
    return hashlib.sha256(data).hexdigest()
def check(path):
    with closing(sqlite3.connect(path)) as c:
        if c.execute("PRAGMA integrity_check").fetchall() != [("ok",)]:
            raise RuntimeError("Integrity check failed")
def install(data):
    import tempfile
    with tempfile.TemporaryDirectory() as folder:
        local = pathlib.Path(folder) / "payload.db"
        local.write_bytes(data)
        remote = "/data/local/tmp/lifetrack-load-" + __import__("uuid").uuid4().hex + ".db"
        try:
            adb("push", str(local), remote)
            adb("shell", "chmod", "644", remote)
            run("cp", remote, "databases/lifetrack.loadtmp")
        finally:
            adb("shell", "rm", "-f", remote)
    if digest(read("databases/lifetrack.loadtmp")) != digest(data):
        raise RuntimeError("Upload verification failed")
    run("rm", "-f", DB+"-journal", DB+"-wal", DB+"-shm")
    run("mv", "databases/lifetrack.loadtmp", DB)
    if digest(read(DB)) != digest(data):
        raise RuntimeError("Installed database verification failed")
def main():
    p=argparse.ArgumentParser()
    p.add_argument("action", choices=["START","RESTORE","RETRY"])
    p.add_argument("--count", type=int, default=10000)
    p.add_argument("--days", type=int, default=365)
    a=p.parse_args()
    serial=adb("get-serialno").decode().strip()
    backup=ROOT/"original.db"
    manifest=ROOT/"manifest.json"
    if a.action=="RESTORE":
        meta=json.loads(manifest.read_text())
        data=backup.read_bytes()
        if meta["serial"]!=serial or meta["sha256"]!=digest(data):
            raise RuntimeError("Device or backup mismatch")
        check(backup)
        stop()
        install(data)
        manifest.unlink()
        print("Original database restored and verified. Backup retained:", backup)
        return
    if a.action=="RETRY":
        meta=json.loads(manifest.read_text())
        data=backup.read_bytes()
        if meta["serial"]!=serial or meta["sha256"]!=digest(data):
            raise RuntimeError("Device or backup mismatch")
        stop()
        if digest(read(DB))!=digest(data):
            raise RuntimeError("Original database changed; refusing retry")
        for suffix in ("-journal","-wal"):
            size=run("sh","-c", "'if [ -f "+DB+suffix+" ]; then wc -c < "+DB+suffix+"; else echo 0; fi'").strip()
            if int(size)!=0:
                raise RuntimeError("Nonempty SQLite sidecar; refusing retry")
        test=ROOT/"test.db"
        check(test)
        install(test.read_bytes())
        print("Test database installed. All changes during test will be discarded by RESTORE.")
        return
    if manifest.exists():
        raise RuntimeError("Active backup exists; RESTORE before starting another test")
    if ROOT.exists() and not backup.is_file():
        raise RuntimeError("Unexpected backup directory contents; refusing replacement")
    if not 1<=a.count<=100000 or not 1<=a.days<=3650:
        raise ValueError("Invalid count/days")
    stop()
    # Refuse active or nonempty sidecars rather than risk an inconsistent snapshot.
    for suffix in ("-journal","-wal"):
        size=run("sh","-c", "'if [ -f "+DB+suffix+" ]; then wc -c < "+DB+suffix+"; else echo 0; fi'").strip()
        if int(size)!=0:
            raise RuntimeError("Nonempty SQLite sidecar; reopen and close app cleanly before retry")
    data=read(DB)
    staging=pathlib.Path(tempfile.mkdtemp(prefix="LifeTrack-load-staging-", dir=ROOT.parent))
    staged_backup=staging/"original.db"
    staged_backup.write_bytes(data)
    check(staged_backup)
    test=staging/"test.db"
    test.write_bytes(data)
    rng=random.Random(42)
    now=int(time.time()*1000)
    with closing(sqlite3.connect(test)) as c, c:
        if c.execute("PRAGMA user_version").fetchone()[0] not in (10, 11):
            raise RuntimeError("Unsupported schema version")
        rows=[]
        for i in range(a.count):
            ts=now-rng.randrange(a.days*86400000)
            typ=rng.choice(["HEALTHY","UNHEALTHY","AVOIDED","WATER","WATER","AEROBIC"])
            food=typ in ("HEALTHY","UNHEALTHY")
            rows.append((ts,typ,rng.choice(["MEAL","SNACK"]) if food else "",100 if typ=="HEALTHY" else 0 if food else None,"WALK" if typ=="AEROBIC" else "",rng.randint(10,60) if typ=="AEROBIC" else 0,rng.choice([200,250,500]) if typ=="WATER" else 0))
        c.executemany("INSERT INTO unhealthy_eating_events(created_at,event_type,food_kind,healthy_percent,activity_kind,minutes,milliliters) VALUES(?,?,?,?,?,?,?)",rows)
        c.executemany("INSERT INTO weight_entries(created_at,grams) VALUES(?,?)",[(now-i*86400000,80000+rng.randint(-3000,3000)) for i in range(a.days)])
    check(test)
    (staging/"manifest.json").write_text(json.dumps({"serial":serial,"sha256":digest(data)}))
    if digest(staged_backup.read_bytes()) != digest(data) or digest(read(DB)) != digest(data):
        raise RuntimeError("Backup or original changed; refusing installation")
    if manifest.exists():
        raise RuntimeError("Active backup exists; refusing replacement")
    previous = ROOT.with_name(ROOT.name + "-previous-" + uuid.uuid4().hex)
    if ROOT.exists():
        ROOT.rename(previous)
    try:
        staging.rename(ROOT)
    except Exception:
        if previous.exists() and not ROOT.exists():
            previous.rename(ROOT)
        raise
    install((ROOT/"test.db").read_bytes())
    if previous.exists():
        shutil.rmtree(previous)
    print("Test database installed. All changes during test will be discarded by RESTORE.")
if __name__=="__main__":
    main()
