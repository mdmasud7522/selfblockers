import json, os, time, urllib.request, urllib.error
token = os.environ["GH_TOKEN"]
repo = os.environ["GITHUB_REPOSITORY"]
base = f"https://api.github.com/repos/{repo}/actions/artifacts"
headers = {"Authorization": f"Bearer {token}", "Accept": "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28"}
def req(method, url):
    for attempt in range(6):
        r = urllib.request.Request(url, method=method, headers=headers)
        try:
            with urllib.request.urlopen(r) as resp:
                body = resp.read()
                return resp.status, json.loads(body) if body else {}
        except urllib.error.HTTPError as e:
            if e.code in (403, 429) and attempt < 5:
                wait = int(e.headers.get("Retry-After", "20"))
                print(f"rate limited ({e.code}), waiting {wait}s", flush=True)
                time.sleep(wait)
                continue
            return e.code, {}
artifacts, page = [], 1
while True:
    status, data = req("GET", f"{base}?per_page=100&page={page}")
    assert status == 200, f"list failed {status}"
    artifacts.extend(data.get("artifacts", []))
    if len(data.get("artifacts", [])) < 100:
        break
    page += 1
artifacts.sort(key=lambda a: a["created_at"], reverse=True)
print(f"BEFORE total={len(artifacts)}")
keep = artifacts[0]
print(f"KEEP id={keep['id']} name={keep['name']} created_at={keep['created_at']}")
deleted = failed = 0
for a in artifacts[1:]:
    status, _ = req("DELETE", f"{base}/{a['id']}")
    if status == 204:
        deleted += 1
    else:
        failed += 1
        print(f"FAILED id={a['id']} status={status}")
    time.sleep(0.3)
print(f"DELETED={deleted} FAILED={failed}")
status, data = req("GET", f"{base}?per_page=100")
remaining = data.get("artifacts", [])
print(f"AFTER total_count={data.get('total_count')} remaining_ids={[x['id'] for x in remaining]}")
assert failed == 0 and data.get("total_count") == 1 and remaining[0]["id"] == keep["id"]
print("CLEANUP OK")
