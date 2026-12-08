"""THROWAWAY SPIKE: can we get a Gemini API key from the user's own Google account automatically?

Chain: Google sign-in (OAuth) -> create a Cloud project -> enable Gemini API -> create a restricted key -> test it.
Runs on the PC with the standard library only. The Android app will do the same HTTP calls later.

Usage:  py -3 auto_key_spike.py client_secret.json
"""
import base64, hashlib, http.server, json, secrets, sys, time, urllib.error, urllib.parse, urllib.request, webbrowser

SCOPE = "https://www.googleapis.com/auth/cloud-platform"
GEMINI = "generativelanguage.googleapis.com"


def call(method, url, token=None, body=None, form=None):
    data, headers = None, {}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    if body is not None:
        data, headers["Content-Type"] = json.dumps(body).encode(), "application/json"
    if form is not None:
        data = urllib.parse.urlencode(form).encode()
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req) as r:
            return json.loads(r.read() or b"{}")
    except urllib.error.HTTPError as e:
        sys.exit(f"\nHATA {e.code} {method} {url}\n{e.read().decode()}")


def wait(op, base, token):
    while not op.get("done"):
        time.sleep(2)
        op = call("GET", f"{base}/{op['name']}", token)
    if "error" in op:
        sys.exit(f"\nIslem basarisiz: {op['error']}")
    return op.get("response", {})


def sign_in(client):
    verifier = secrets.token_urlsafe(64)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=").decode()
    got = {}

    class H(http.server.BaseHTTPRequestHandler):
        def do_GET(self):
            got.update(urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query))
            self.send_response(200); self.end_headers()
            self.wfile.write("Tamam, bu sekmeyi kapatabilirsin.".encode())

        def log_message(self, *a):
            pass

    srv = http.server.HTTPServer(("127.0.0.1", 0), H)
    redirect = f"http://127.0.0.1:{srv.server_port}"
    webbrowser.open(client["auth_uri"] + "?" + urllib.parse.urlencode({
        "client_id": client["client_id"], "redirect_uri": redirect, "response_type": "code",
        "scope": SCOPE, "code_challenge": challenge, "code_challenge_method": "S256"}))
    print("Tarayicida Google girisi acildi...")
    while "code" not in got and "error" not in got:
        srv.handle_request()
    if "error" in got:
        sys.exit(f"Giris iptal: {got['error']}")
    tok = call("POST", client["token_uri"], form={
        "client_id": client["client_id"], "client_secret": client["client_secret"], "code": got["code"][0],
        "code_verifier": verifier, "grant_type": "authorization_code", "redirect_uri": redirect})
    return tok["access_token"]


def main():
    client = json.load(open(sys.argv[1]))["installed"]
    t0 = time.time()
    token = sign_in(client)
    print(f"1/4 Giris tamam ({time.time() - t0:.0f} sn)")

    project_id = "elyazisi-" + secrets.token_hex(4)
    wait(call("POST", "https://cloudresourcemanager.googleapis.com/v3/projects", token,
              {"projectId": project_id, "displayName": "El Yazisi Okuyucu"}),
         "https://cloudresourcemanager.googleapis.com/v3", token)
    print(f"2/4 Proje acildi: {project_id} ({time.time() - t0:.0f} sn)")

    wait(call("POST", f"https://serviceusage.googleapis.com/v1/projects/{project_id}/services/{GEMINI}:enable", token, {}),
         "https://serviceusage.googleapis.com/v1", token)
    print(f"3/4 Gemini API acildi ({time.time() - t0:.0f} sn)")

    key = wait(call("POST", f"https://apikeys.googleapis.com/v2/projects/{project_id}/locations/global/keys", token,
                    {"displayName": "El Yazisi Okuyucu", "restrictions": {"apiTargets": [{"service": GEMINI}]}}),
               "https://apikeys.googleapis.com/v2", token)["keyString"]
    print(f"4/4 Anahtar olustu: {key[:6]}...{key[-4:]} ({time.time() - t0:.0f} sn)")

    # A fresh key can take a few seconds to become valid; retry briefly.
    for _ in range(10):
        try:
            with urllib.request.urlopen(f"https://{GEMINI}/v1beta/models?key={key}") as r:
                n = len(json.loads(r.read()).get("models", []))
            print(f"TEST OK: anahtar calisiyor, {n} model gorunuyor. Toplam {time.time() - t0:.0f} sn.")
            return
        except urllib.error.HTTPError as e:
            last = f"{e.code} {e.read().decode()[:300]}"
            time.sleep(3)
    sys.exit(f"Anahtar olustu ama test basarisiz: {last}")


if __name__ == "__main__":
    main()
