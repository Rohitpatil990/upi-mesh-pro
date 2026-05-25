import subprocess, sys, urllib.request, urllib.error, json
from pathlib import Path

print('Running backend diagnostics...')

cwd = Path(__file__).resolve().parent.parent
print('Repo root:', cwd)

def run(cmd):
    print('\n$', ' '.join(cmd))
    p = subprocess.run(cmd, capture_output=True, text=True, cwd=str(cwd / 'deployment' / 'docker'))
    print(p.stdout)
    if p.stderr:
        print('ERR>', p.stderr)
    return p

# 1) docker compose ps
run(['docker','compose','ps'])

# 2) recent backend logs
run(['docker','compose','logs','--no-color','--tail','200','backend'])

# 3) try requests to backend endpoints
hosts = ['http://localhost:8080','http://127.0.0.1:8080']
endpoints = ['/actuator/health','/swagger-ui.html','/api/v1/mesh/state']
for h in hosts:
    for e in endpoints:
        url = h + e
        try:
            print('\nGET', url)
            req = urllib.request.Request(url, headers={'User-Agent':'diag/1.0'})
            with urllib.request.urlopen(req, timeout=5) as r:
                ct = r.getheader('Content-Type')
                body = r.read(1024)
                print('STATUS', r.status, 'CT=', ct)
                print(body.decode('utf-8', errors='replace')[:1000])
        except urllib.error.HTTPError as he:
            print('HTTPError', he.code, he.reason)
            try:
                print(he.read().decode('utf-8', errors='replace')[:1000])
            except:
                pass
        except Exception as ex:
            print('ERR', type(ex).__name__, ex)

print('\nDiagnostics complete.')
