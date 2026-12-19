"""Loopback-only contract test. No production config, credentials or email.

Use throwaway opaque payloads to test server permissions and storage, not
client cryptography. Requires requests, pyotp, aiosmtpd and VAULTWARDEN_BIN.
"""
import base64
import email
import email.policy
import os
from pathlib import Path
import re
import socket
import subprocess
import tempfile
import time
import unittest
import uuid

import pyotp
import requests
from aiosmtpd.controller import Controller


def marker():
    return base64.b64encode(os.urandom(32)).decode()


def free_port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


class Mailbox:
    token = None
    reject = False

    async def handle_DATA(self, server, session, envelope):
        if self.reject:
            return "550 Simulated mail outage"
        msg = email.message_from_bytes(envelope.content, policy=email.policy.default)
        for part in msg.walk():
            if part.get_content_type() in ("text/plain", "text/html"):
                match = re.search(r"token=([\w.-]+)", part.get_content(), re.I)
                if match:
                    self.token = match[1]
        return "250 OK"

    def take(self):
        token, self.token = self.token, None
        if not token:
            raise AssertionError("Missing local invitation")
        return token


class FamilyTest(unittest.TestCase):
    def setUp(self):
        self.binary = str(Path(os.environ["VAULTWARDEN_BIN"]).resolve(strict=True))
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = tmp.name
        self.mail = Mailbox()
        self.smtp = Controller(self.mail, hostname="127.0.0.1", port=free_port())
        self.smtp.start()
        self.addCleanup(self.smtp.stop)
        self.port = free_port()
        self.url = f"http://127.0.0.1:{self.port}"
        self.http = requests.Session()
        self.http.trust_env = False
        self.addCleanup(self.http.close)
        self.start()

    def start(self):
        env = dict(PATH=os.defpath, HOME=self.root, DATA_FOLDER=self.root,
                   DOMAIN=self.url, ROCKET_ADDRESS="127.0.0.1", ROCKET_PORT=str(self.port),
                   WEB_VAULT_ENABLED="false", SMTP_HOST="127.0.0.1",
                   SMTP_PORT=str(self.smtp.port), SMTP_SECURITY="off",
                   SMTP_FROM="test@example.com", ICON_SERVICE="internal",
                   DISABLE_ICON_DOWNLOAD="true", LOGIN_RATELIMIT_MAX_BURST="50")
        self.server = subprocess.Popen([self.binary], cwd=self.root, env=env,
                                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        self.addCleanup(self.stop, self.server)
        for _ in range(150):
            self.assertIsNone(self.server.poll(), "Vaultwarden failed to start")
            try:
                if self.http.get(self.url + "/alive", timeout=1).ok:
                    return
            except requests.ConnectionError:
                pass
            time.sleep(.1)
        self.fail("Server startup timed out")

    @staticmethod
    def stop(server):
        if server.poll() is None:
            server.terminate()
            server.wait(timeout=15)

    def api(self, user, path, body=None, method=None, denied=False, **kwargs):
        headers = {"Authorization": "Bearer " + user["token"]} if user else {}
        response = self.http.request(method or ("GET" if body is None else "POST"),
                                     self.url + "/api/" + path, headers=headers,
                                     json=body, allow_redirects=False, timeout=15, **kwargs)
        if denied:
            self.assertIn(response.status_code, (400, 401, 403, 404))
            return
        self.assertTrue(200 <= response.status_code < 300,
                        f"{path.split('/')[0]} returned {response.status_code}")
        if response.content and "json" in response.headers.get("Content-Type", ""):
            return response.json()

    def login(self, user):
        data = dict(grant_type="password", username=user["email"], password=user["password"],
                    scope="api offline_access", client_id="web", deviceType="9",
                    deviceIdentifier=user["device"], deviceName="Family test")
        response = self.http.post(self.url + "/identity/connect/token", data=data,
                                  allow_redirects=False, timeout=15)
        self.assertEqual(response.status_code, 200, response.json().get("message"))
        user["token"] = response.json()["access_token"]
        self.assertTrue(response.json()["Key"] == user["key"])

    def register(self, index):
        user = dict(email=f"family{index}@example.com", password=marker(),
                    key=marker(), device=str(uuid.uuid4()))
        verification = self.http.post(self.url + "/identity/accounts/register/send-verification-email",
                                      json=dict(email=user["email"]), timeout=15, allow_redirects=False)
        self.assertEqual(verification.status_code, 200)
        body = dict(emailVerificationToken=verification.text, email=user["email"], masterPasswordHash=user["password"],
                    key=user["key"], kdf=0, kdfIterations=600000,
                    keys=dict(publicKey=marker(), encryptedPrivateKey=marker()))
        response = self.http.post(self.url + "/identity/accounts/register/finish",
                                  json=body, allow_redirects=False, timeout=15)
        self.assertEqual(response.status_code, 200, response.json().get("message"))
        self.login(user)
        user["id"] = self.api(user, "accounts/profile")["id"]
        return user

    def members(self):
        return self.api(self.owner, self.org + "/users")["data"]

    def enroll(self, user):
        self.api(self.owner, self.org + "/users/invite",
                 dict(emails=[user["email"]], type=2, groups=[], collections=[]))
        member = next(m for m in self.members() if m["email"] == user["email"])
        route = self.org + "/users/" + member["id"]
        user["route"] = route
        token = self.mail.take()
        self.api(user, route + "/accept", dict(token=token), denied=True)
        self.api(user, route + "/accept", dict(token=token, resetPasswordKey=marker()))
        self.api(self.owner, route + "/confirm", dict(key=marker()))
        self.api(user, self.org + "/users/" + user["id"] + "/reset-password-enrollment",
                 dict(resetPasswordKey=None), "PUT", denied=True)

        self.api(user, "emergency-access/invite",
                 dict(email=self.owner["email"], type=0, waitTimeDays=1))
        contact, = self.api(user, "emergency-access/trusted")["data"]
        view = "emergency-access/" + contact["id"]
        user["view"] = view
        self.api(self.owner, view + "/accept", dict(token=self.mail.take()))
        self.api(user, view + "/confirm", dict(key=marker()))
        self.api(self.owner, view + "/initiate", {})
        self.api(self.owner, view + "/view", {}, denied=True)
        self.api(user, view + "/approve", {})

    def note(self, user):
        return self.api(user, "ciphers", dict(encryptedFor=user["id"], type=2,
                                              name=marker(), secureNote=dict(type=0)))["id"]

    def test_family(self):
        self.owner, *users = [self.register(i) for i in range(5)]
        org = self.api(self.owner, "organizations", dict(
            name="Family", billingEmail=self.owner["email"], collectionName=marker(),
            key=marker(), planType=0, keys=dict(publicKey=marker(), encryptedPrivateKey=marker())))
        self.org = "organizations/" + org["id"]
        self.api(self.owner, self.org + "/policies/8", dict(
            policy=dict(enabled=True, data=dict(autoEnrollEnabled=True))), "PUT")
        policy = self.api(self.owner, self.org + "/policies/8")
        self.assertTrue(policy["enabled"] and policy["data"]["autoEnrollEnabled"])
        for user in users:
            self.enroll(user)
        self.assertEqual(sum(m["resetPasswordEnrolled"] for m in self.members()), 4)
        self.assertEqual({e["grantorId"] for e in self.api(self.owner, "emergency-access/granted")["data"]
                          if e["status"] == 4 and e["type"] == 0}, {u["id"] for u in users})
        first, other = users[:2]
        view = first["view"] + "/view"
        route = first["route"]
        self.api(other, view, {}, denied=True)
        self.api(other, route + "/reset-password-details", denied=True)
        self.api(self.owner, route + "/reset-password-details")
        self.note(self.owner)
        self.note(other)
        note = self.note(first)
        self.assertEqual([x["id"] for x in self.api(self.owner, view, {})["ciphers"]], [note])
        data = os.urandom(180000)
        attachment = "ciphers/" + note + "/attachment/"
        item = self.api(first, attachment + "v2",
                        dict(key=marker(), fileName=marker(), fileSize=len(data)))
        self.api(first, attachment + item["attachmentId"], method="POST",
                 files={"data": ("blob", data, "application/octet-stream")})
        second = self.note(first)
        self.stop(self.server)
        self.start()
        self.login(self.owner)
        for outage in (True, False, False):
            self.mail.reject = outage
            password, key = marker(), marker()
            self.api(self.owner, route + "/recover-account", dict(
                resetMasterPassword=True, resetTwoFactor=False, key=key,
                newMasterPasswordHash=password), "PUT", denied=outage)
            if not outage:
                first.update(password=password, key=key)
            self.login(first)
            self.assertEqual(len(self.api(first, "accounts/profile")["organizations"]), 1)
            entries = {x["id"]: x for x in self.api(self.owner, view, {})["ciphers"]}
            self.assertEqual(set(entries), {note, second})
            url = entries[note]["attachments"][0]["url"]
            self.assertTrue(url.startswith(self.url + "/attachments/"))
            download = self.http.get(url, allow_redirects=False, timeout=10)
            self.assertEqual(download.status_code, 200)
            self.assertEqual(len(download.content), len(data))
            self.assertTrue(download.content == data)
        # Enable a real second factor on a separate synthetic account. Verify
        # its enrollment via the manager without handling a second login.
        auth = dict(masterPasswordHash=other["password"])
        secret = self.api(other, "two-factor/get-authenticator", auth)["key"]
        self.api(other, "two-factor/authenticator",
                 dict(**auth, key=secret, token=pyotp.TOTP(secret).now()))
        self.api(self.owner, other["route"] + "/recover-account", dict(
            resetMasterPassword=True, resetTwoFactor=False, key=marker(),
            newMasterPasswordHash=marker()), "PUT")
        self.assertTrue(next(m for m in self.members() if m["userId"] == other["id"])["twoFactorEnabled"])
        self.api(first, first["view"] + "/delete", {})
        self.api(self.owner, view, {}, denied=True)
        self.api(self.owner, route + "/reset-password-details")
        self.api(first, self.org + "/leave", {})
        self.api(self.owner, route + "/reset-password-details", denied=True)
        self.assertEqual({x["id"] for x in self.api(first, "ciphers")["data"]}, {note, second})
