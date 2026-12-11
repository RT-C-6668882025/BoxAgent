"""Run against the Android 9 test emulator only. ADB is a test dependency."""
import base64
import hashlib
import http.client
import json
import re
import ssl
import subprocess
import time
import uuid
import xml.etree.ElementTree as ET

def adb(*args):
    return subprocess.check_output(["adb", *args], text=True)

def screen():
    path = "/data/local/tmp/boxagent-smoke.xml"
    adb("shell", "uiautomator", "dump", path)
    root = ET.fromstring(adb("shell", "cat", path))
    for node in root.iter("node"):
        if node.get("resource-id") == "io.boxagent:id/status":
            return node.get("text", "")
    raise RuntimeError("BoxAgent status view not found")

def main():
    adb("shell", "input", "keyevent", "224")
    adb("shell", "wm", "dismiss-keyguard")
    adb("shell", "am", "start", "-n", "io.boxagent/.Main")
    for attempt in range(8):
        time.sleep(2)
        view = screen()
        addr = re.search(r"https://([\d.]+:8765)", view)
        if addr:
            break
    if not addr:
        raise RuntimeError("LAN service is unavailable: " + view[:30])
    host = addr.group(1)
    pin = re.search(r"配对码\s+(\d{6})", view).group(1)
    fingerprint = "".join(re.findall(r"[A-F0-9]{32}", view))
    assert len(fingerprint) == 64
    adb("emu", "redir", "add", "tcp:28765:8765")
    cookie = ""
    def call(path, body=None, expected=200, session=True, token=None, origin=None):
        # Pin the exact Android Keystore certificate shown on the TV screen.
        conn = http.client.HTTPSConnection("127.0.0.1", 28765, timeout=12,
                                          context=ssl._create_unverified_context())
        conn.connect()
        try:
            observed = hashlib.sha256(conn.sock.getpeercert(binary_form=True)).hexdigest()
            assert observed.upper() == fingerprint
            headers = {"Host": host, "Content-Type": "application/json"}
            if session and cookie:
                headers["Cookie"] = cookie
            if token:
                headers["Authorization"] = "Bearer " + token
            if origin:
                headers["Origin"] = origin
            method = "GET" if body is None else "POST"
            conn.request(method, path, None if body is None else json.dumps(body), headers)
            response = conn.getresponse()
            raw = response.read()
            assert response.status == expected, (path, response.status, raw[:150])
            content = json.loads(raw) if raw and body is not None else raw
            return content, response.getheader("Set-Cookie", "")
        finally:
            conn.close()

    assert b"BoxAgent" in call("/")[0]
    call("/api/status", {}, expected=401)
    call("/api/pair", {"code": "invalid"}, expected=403)
    _, issued = call("/api/pair", {"code": pin})
    assert "HttpOnly" in issued and "Secure" in issued
    cookie = issued.split(";")[0]
    call("/api/status", {}, expected=403, origin="https://foreign.invalid")
    status = call("/api/status", {})[0]
    assert status["api"] == 28 and status["memoryTotalMiB"] > 0
    print("PASS TLS fingerprint, pairing, authentication, origin and live API 28 status")
    name = "smoke-" + uuid.uuid4().hex + ".txt"
    data = base64.b64encode("来自手机".encode()).decode()
    call("/api/upload", {"name": name, "data": data})
    assert call("/api/download", {"name": name})[0]["data"] == data
    call("/api/delete", {"name": name}, expected=409)
    call("/api/delete", {"name": name, "confirm": True})
    assert name not in [f["name"] for f in call("/api/files", {})[0]]
    print("PASS file round trip and deletion confirmation")
    tok = call("/api/mcp-token", {})[0]["token"]
    rpc = {"jsonrpc": "2.0", "id": 1, "method": "tools/list"}
    call("/mcp", rpc, expected=401)
    tools = call("/mcp", rpc, session=False, token=tok)[0]["result"]["tools"]
    assert "device.status" in [t["name"] for t in tools]
    rpc.update(method="tools/call", params={"name": "device.status", "arguments": {}})
    result = call("/mcp", rpc, session=False, token=tok)[0]["result"]["content"]
    assert json.loads(result[0]["text"])["api"] == 28
    call("/api/frame", {}, expected=409)
    call("/api/control", {"action": "back"}, expected=409)
    print("PASS MCP token isolation, real tool result and permission denials")
    adb("emu", "redir", "del", "tcp:28765")

if __name__ == "__main__":
    main()
