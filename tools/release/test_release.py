"""Tests for release.py. A small server on this machine stands in for Modrinth and CurseForge."""
import contextlib
import email
import email.policy
import io
import json
import os
import tempfile
import threading
import unittest
import zipfile
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from unittest import mock

import release

FABRIC = """
mod.version = "1.2.0"
["26.4"]
mod.mc_releases = ["26.4", "26.4.1"]
["1.21.11"]
mod.mc_releases = ["1.21.11"]
"""
NEOFORGE = 'mod.version = "1.2.0"\n["26.4"]\nmod.mc_releases = ["26.4"]\n'
CHANGES = "# Changelog\n\nIntro.\n\n## 1.2.0 (2027-01-02)\n\n- New: *this*\n\n## 1.1.0\n\n- Old\n"
MODRINTH_KEY, CURSEFORGE_KEY = "mrp_secret_one", "cf-secret-two"


def fabric_jar(needs=("fabric-api",), version="1.2.0", environment="client"):
    meta = {"id": "tactile_controller", "name": "Tactile", "version": version, "environment": environment,
            "depends": {"minecraft": "~26.4", "java": ">=25", "fabricloader": ">=0.20", **{n: "*" for n in needs}}}
    return {"fabric.mod.json": json.dumps(meta)}


def neoforge_jar():
    return {"META-INF/neoforge.mods.toml": '[[mods]]\nmodId = "tactile_controller"\ndisplayName = "Tactile"\nversion = "1.2.0"\n'
                                           '[[dependencies.tactile_controller]]\nmodId = "neoforge"\ntype = "required"\n'
                                           '[[dependencies.tactile_controller]]\nmodId = "minecraft"\ntype = "required"\n'}


class Repo(unittest.TestCase):
    """A made-up repository with two Fabric versions and one NeoForge version."""

    notices = {"LICENSE-tactile": "", "THIRD-PARTY.txt": ""}

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.write("fabric/stonecutter.properties.toml", FABRIC)
        self.write("neoforge/stonecutter.properties.toml", NEOFORGE)
        self.write("core/build.gradle.kts", 'plugins {}\nversion = "1.2.0"\n')
        self.write("CHANGELOG.md", CHANGES)
        targets = [("fabric", "26.4", ":fabric:26.4:runClientGameTest"), ("fabric", "1.21.11", ""), ("neoforge", "26.4", "")]
        self.write(release.TARGETS, json.dumps([
            {"name": f"{layer}-{node}", "path": f":{layer}:{node}", "dir": f"{layer}/versions/{node}", "node": node, "gameTest": g}
            for layer, node, g in targets]))
        self.jar("fabric-26.4", fabric_jar())
        self.jar("fabric-1.21.11", fabric_jar())
        self.jar("neoforge-26.4", neoforge_jar())

    def write(self, name, text):
        (self.root / name).parent.mkdir(parents=True, exist_ok=True)
        (self.root / name).write_text(text)

    def jar(self, target, files, name="tactile.jar"):
        folder = self.root / "jars" / target
        folder.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(folder / name, "w") as z:
            for path, text in {**self.notices, **files}.items():
                z.writestr(path, text)

    def stage(self, tag=None):
        return release.stage(self.root, self.root / "jars", self.root / "out", tag)

    def assertStops(self, text, call, *args):
        with self.assertRaises(release.ReleaseError) as e:
            call(*args)
        self.assertIn(text, str(e.exception))


class Check(Repo):
    def test_agree(self):
        self.assertEqual(release.check(self.root, "v1.2.0"), ("1.2.0", "- New: *this*"))

    def test_wrong_tag(self):
        for tag in ("v1.3.0", "1.2.0", "V1.2.0", ""):
            self.assertStops("the tag must be v1.2.0", release.check, self.root, tag)

    def test_versions_differ(self):
        self.write("core/build.gradle.kts", 'version = "1.1.0"\n')
        self.assertStops("core/build.gradle.kts says 1.1.0", release.check, self.root)

    def test_changelog_behind(self):
        self.write("CHANGELOG.md", "## 1.1.0\n\n- Old\n")
        self.assertStops("CHANGELOG.md is 1.1.0", release.check, self.root)

    def test_changelog_empty(self):
        self.write("CHANGELOG.md", "## 1.2.0\n\n## 1.1.0\n\n- Old\n")
        self.assertStops("no notes under 1.2.0", release.check, self.root)

    def test_unreleased_notes_stop_only_a_release(self):
        self.write("CHANGELOG.md", "## Unreleased\n\n- Next\n\n## 1.2.0\n\n- New\n")
        release.check(self.root)
        self.assertStops("Unreleased", release.check, self.root, "v1.2.0")


class GameChecks(Repo):
    def count(self, log):
        self.write("log", log)
        return release.game_checks(self.root / "log")

    def test_a_game_that_never_started(self):
        with self.assertRaisesRegex(release.ReleaseError, "^0 in-game checks ran"):
            self.count("Could not load EGL library\nFailed to create window\nBUILD SUCCESSFUL in 15s\n")

    def test_enough_checks_or_too_few(self):
        line = "[10:06:53] [Test thread/INFO] (Minecraft) [STDOUT]: [tactile-gametest] ok: L3 sneaks\n"
        self.assertEqual(release.MIN_GAME_CHECKS, self.count(line * release.MIN_GAME_CHECKS))
        with self.assertRaises(release.ReleaseError):
            self.count(line * (release.MIN_GAME_CHECKS - 1))


class Stage(Repo):
    def test_every_version_and_loader(self):
        plan = self.stage("v1.2.0")
        self.assertEqual([f["file"] for f in plan["files"]],
                         ["tactile-fabric-1.2.0+26.4.jar", "tactile-fabric-1.2.0+1.21.11.jar", "tactile-neoforge-1.2.0+26.4.jar"])
        first, _, neo = plan["files"]
        self.assertEqual(first["modrinth"]["game_versions"], ["26.4", "26.4.1"])
        self.assertEqual(first["modrinth"]["dependencies"], [{"project_id": "P7dR8mSH", "dependency_type": "required"}])
        self.assertEqual(first["curseforge"]["gameVersionNames"], ["26.4", "26.4.1", "Fabric", "Client", "Java 25"])
        self.assertEqual(neo["modrinth"]["loaders"], ["neoforge"])
        self.assertEqual(neo["modrinth"]["dependencies"], [])
        self.assertNotIn("relations", neo["curseforge"])
        self.assertEqual({f["modrinth"]["environment"] for f in plan["files"]}, {"client_only"})
        self.assertIn("**none for this one**", release.describe(plan))

    def test_a_version_with_no_releases_is_only_tested(self):
        self.write("fabric/stonecutter.properties.toml", FABRIC.replace('["1.21.11"]\nmod.mc_releases = ["1.21.11"]',
                                                                        '["1.21.11"]\nmod.mc_releases = []'))
        with contextlib.redirect_stdout(io.StringIO()):
            plan = self.stage()
        self.assertEqual([":fabric:26.4", ":neoforge:26.4"], [f["target"] for f in plan["files"]])

    def test_missing_jar(self):
        (self.root / "jars/neoforge-26.4/tactile.jar").unlink()
        self.assertStops(":neoforge:26.4: expected one mod jar", self.stage)

    def test_sources_and_dev_jars_are_left_out(self):
        self.jar("fabric-26.4", {}, "tactile-sources.jar")
        self.jar("fabric-26.4", {}, "tactile-dev.jar")
        self.assertEqual(len(self.stage()["files"]), 3)

    def test_two_nodes_for_one_game_version(self):
        self.write("fabric/stonecutter.properties.toml", FABRIC.replace('["1.21.11"]\nmod.mc_releases = ["1.21.11"]',
                                                                        '["1.21.11"]\nmod.mc_releases = ["26.4"]'))
        self.assertStops("both say they're for Minecraft 26.4", self.stage)

    def test_no_game_versions(self):
        self.write("neoforge/stonecutter.properties.toml", 'mod.version = "1.2.0"\n')
        self.assertStops("no mod.mc_releases", self.stage)

    def test_unknown_dependency(self):
        self.jar("fabric-26.4", fabric_jar(needs=("fabric-api", "surprise")))
        self.assertStops("surprise", self.stage)

    def test_wrong_jar_version_or_side(self):
        self.jar("fabric-26.4", fabric_jar(version="1.1.0"))
        self.assertStops("is version 1.1.0", self.stage)
        self.jar("fabric-26.4", fabric_jar(environment="*"))
        self.assertStops("client-side", self.stage)

    def test_missing_licence_notice(self):
        self.notices = {"LICENSE-tactile": ""}
        self.jar("neoforge-26.4", neoforge_jar())
        self.assertStops("THIRD-PARTY.txt isn't in the jar", self.stage)

    def test_beta(self):
        for f in ("fabric/stonecutter.properties.toml", "neoforge/stonecutter.properties.toml", "core/build.gradle.kts", "CHANGELOG.md"):
            self.write(f, (self.root / f).read_text().replace("1.2.0", "1.2.0-beta.1"))
        for target, files in (("fabric-26.4", fabric_jar(version="1.2.0-beta.1")), ("fabric-1.21.11", fabric_jar(version="1.2.0-beta.1")),
                              ("neoforge-26.4", {k: v.replace("1.2.0", "1.2.0-beta.1") for k, v in neoforge_jar().items()})):
            self.jar(target, files)
        plan = self.stage("v1.2.0-beta.1")
        self.assertEqual({f["modrinth"]["version_type"] for f in plan["files"]}, {"beta"})


class FakeSites(BaseHTTPRequestHandler):
    """Both sites on one address. `server` holds what they have and how the next uploads should fail."""

    def reply(self, code, data, headers=()):
        self.send_response(code)
        for k, v in headers:
            self.send_header(k, v)
        self.end_headers()
        self.wfile.write(json.dumps(data).encode())

    def log_message(self, *args):
        pass

    def allowed(self):
        self.server.seen.append((self.command, self.path, dict(self.headers)))
        cf = self.path.startswith("/api/")
        ok = self.headers.get("X-Api-Token") == CURSEFORGE_KEY if cf else self.headers.get("Authorization") == MODRINTH_KEY
        if not ok:
            self.reply(401, {"error": "bad key " + str(self.headers.get("Authorization") or self.headers.get("X-Api-Token"))})
        return ok

    def do_GET(self):
        s = self.server
        if not self.allowed():
            return
        path = self.path.split("?")[0]
        if path == "/project/tactile":
            self.reply(200, {"id": "AABBCCDD"})
        elif path == "/tag/game_version":
            self.reply(200, [{"version": v} for v in s.minecraft])
        elif path == "/project/tactile/version":
            self.reply(200, s.modrinth)
        elif path == "/api/game/versions":
            self.reply(200, [{"id": i, "name": n} for i, n in enumerate(s.minecraft + ["Fabric", "NeoForge", "Client", "Java 25"])])
        else:
            self.reply(404, {})

    def do_POST(self):
        s = self.server
        body = self.rfile.read(int(self.headers["Content-Length"]))
        if not self.allowed():
            return
        message = email.message_from_bytes(b"Content-Type: " + self.headers["Content-Type"].encode() + b"\r\n\r\n" + body,
                                           policy=email.policy.HTTP)
        parts = {p.get_param("name", header="content-disposition"): p for p in message.iter_parts()}
        site = "curseforge" if self.path.startswith("/api/") else "modrinth"
        data = json.loads(parts["metadata" if site == "curseforge" else "data"].get_payload(decode=True))
        file = parts["file"]
        failure = s.failures.get(site, {}).get(file.get_filename())
        if failure == "redirect":
            return self.reply(302, {}, [("Location", s.base + "/elsewhere")])
        if failure == "drop":
            s.uploads.append((site, file.get_filename(), data))
            return self.connection.close()
        if failure:
            return self.reply(failure, {"description": "no"})
        s.uploads.append((site, file.get_filename(), data))
        if site == "modrinth":
            sha = release.hashlib.sha512(file.get_payload(decode=True)).hexdigest()
            s.modrinth.append({"version_number": data["version_number"], "files": [{"hashes": {"sha512": sha}}]})
        self.reply(200, {"id": f"{site}-{len(s.uploads)}"})


class Publish(Repo):
    def setUp(self):
        super().setUp()
        self.plan = self.stage("v1.2.0")
        self.names = [f["file"] for f in self.plan["files"]]
        self.server = HTTPServer(("127.0.0.1", 0), FakeSites)
        self.server.base = f"http://127.0.0.1:{self.server.server_port}"
        self.server.seen, self.server.uploads, self.server.modrinth, self.server.failures = [], [], [], {}
        self.server.minecraft = ["26.4", "26.4.1", "1.21.11"]
        threading.Thread(target=self.server.serve_forever, kwargs={"poll_interval": 0.01}, daemon=True).start()
        self.addCleanup(self.server.server_close)
        self.addCleanup(self.server.shutdown)
        env = {"PUBLISH_ENABLED": "true", "MODRINTH_API": self.server.base, "CURSEFORGE_API": self.server.base,
               "MODRINTH_TOKEN": MODRINTH_KEY, "CURSEFORGE_TOKEN": CURSEFORGE_KEY, "MODRINTH_PROJECT": "tactile",
               "CURSEFORGE_PROJECT": "123", "CURSEFORGE_ALREADY_UPLOADED": ""}
        patch = mock.patch.dict(os.environ, env)
        patch.start()
        self.addCleanup(patch.stop)
        self.attempt = 0

    def publish(self):
        """One try of the workflow's upload job, with the receipts of the tries before it."""
        self.attempt += 1
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            try:
                problems = release.publish(self.root / "out", self.receipts(self.attempt), self.root / "earlier")
            finally:
                self.output = out.getvalue()
        for key in (MODRINTH_KEY, CURSEFORGE_KEY):
            self.assertNotIn(key, self.output + "\n".join(problems))
        return problems

    def receipts(self, attempt):
        folder = self.root / f"earlier/receipts-{attempt}"
        folder.mkdir(parents=True)
        return folder / "receipts.json"

    def uploaded(self, site):
        return [name for s, name, _ in self.server.uploads if s == site]

    def test_everything_goes_up_once(self):
        self.assertEqual(self.publish(), [])
        self.assertEqual(self.uploaded("modrinth"), self.names)
        self.assertEqual(self.uploaded("curseforge"), self.names)
        for (site, _, data), f in zip(self.server.uploads, self.plan["files"] * 2):
            expected = {"project_id": "AABBCCDD", **f["modrinth"]} if site == "modrinth" else f["curseforge"]
            self.assertEqual({**data, "gameVersionNames": None}, {**expected, "gameVersionNames": None})
        self.assertEqual(self.publish(), [])
        self.assertEqual(len(self.server.uploads), 6)

    def test_each_key_goes_only_to_its_own_site(self):
        self.publish()
        for _, path, headers in self.server.seen:
            other = MODRINTH_KEY if path.startswith("/api/") else CURSEFORGE_KEY
            self.assertNotIn(other, str(headers))

    def test_switch_must_be_exactly_true(self):
        for value in ("", "True", "TRUE", "yes", " true", "1"):
            os.environ["PUBLISH_ENABLED"] = value
            self.assertStops("Uploads are off", self.publish)
        self.assertEqual(self.server.seen, [])

    def test_bad_key_on_one_site_uploads_nothing_anywhere(self):
        os.environ["CURSEFORGE_TOKEN"] = "wrong-key"
        with self.assertRaises(release.ReleaseError) as e:
            self.publish()
        self.assertIn("401", str(e.exception))
        self.assertNotIn("wrong-key", str(e.exception))
        self.assertEqual(self.server.uploads, [])

    def test_missing_settings(self):
        for name in ("MODRINTH_TOKEN", "CURSEFORGE_TOKEN", "MODRINTH_PROJECT", "CURSEFORGE_PROJECT"):
            with mock.patch.dict(os.environ, {name: ""}):
                self.assertStops(f"{name} isn't set", self.publish)
        self.assertEqual(self.server.seen, [])

    def test_one_site_refuses_halfway_then_works(self):
        self.server.failures = {"curseforge": {self.names[1]: 422}}
        problems = self.publish()
        self.assertEqual(len(problems), 1)
        self.assertEqual(self.uploaded("modrinth"), self.names)
        self.assertEqual(self.uploaded("curseforge"), self.names[:1])
        self.server.failures = {}
        self.assertEqual(self.publish(), [])
        self.assertEqual(self.uploaded("modrinth"), self.names)
        self.assertEqual(self.uploaded("curseforge"), self.names)

    def test_lost_answer_from_curseforge(self):
        self.server.failures = {"curseforge": {self.names[0]: "drop"}}
        self.assertIn("Files page", "\n".join(self.publish()))
        os.environ["CURSEFORGE_ALREADY_UPLOADED"] = self.names[0]
        self.server.failures = {}
        self.assertEqual(self.publish(), [])
        self.assertEqual(self.uploaded("curseforge"), self.names)

    def test_lost_answer_from_modrinth_is_found_by_itself(self):
        self.server.failures = {"modrinth": {self.names[2]: 502}}
        self.assertIn("502", self.publish()[0])
        self.server.failures = {}
        self.assertEqual(self.publish(), [])
        self.assertEqual(self.uploaded("modrinth"), self.names)

    def test_same_version_with_another_file(self):
        self.publish()
        self.server.modrinth[0]["files"][0]["hashes"]["sha512"] = "0" * 128
        self.assertStops("Modrinth already has a different 1.2.0+26.4-fabric", self.publish)

    def test_rebuilt_jar_is_not_sent_to_curseforge_twice(self):
        self.publish()
        self.server.modrinth.clear()
        self.jar("fabric-26.4", {**fabric_jar(), "extra": "x"})
        self.stage("v1.2.0")
        self.assertStops("CurseForge already has a different", self.publish)

    def test_changed_file(self):
        (self.root / "out" / self.names[0]).write_bytes(b"other")
        self.assertStops("changed since it was tested", self.publish)
        self.assertEqual(self.server.seen, [])

    def test_unknown_game_version(self):
        self.server.minecraft.remove("26.4.1")
        self.assertStops("26.4.1", self.publish)
        self.assertEqual(self.server.uploads, [])

    def test_redirects_are_not_followed(self):
        self.server.failures = {"modrinth": {n: "redirect" for n in self.names}}
        self.assertIn("302", self.publish()[0])
        self.assertFalse([p for _, p, _ in self.server.seen if p == "/elsewhere"])

    def test_keys_need_https(self):
        os.environ["MODRINTH_API"] = "http://example.com"
        self.assertStops("https", self.publish)


if __name__ == "__main__":
    unittest.main()
