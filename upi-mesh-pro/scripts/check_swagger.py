import urllib.request

def test(url):
    try:
        req = urllib.request.Request(url, headers={'User-Agent':'diag/1.0'})
        with urllib.request.urlopen(req, timeout=5) as r:
            print(url, '->', r.status)
            body = r.read(800)
            print(body.decode('utf-8', errors='replace')[:800])
    except Exception as e:
        print(url, 'ERR', type(e).__name__, e)

print('Checking swagger endpoints...')
for u in ['http://localhost:8080/v3/api-docs', 'http://localhost:8080/swagger-ui/index.html', 'http://localhost:8080/swagger-ui.html']:
    test(u)
