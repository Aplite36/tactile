#!/usr/bin/env python3
"""Checks, previews and uploads a release to Modrinth and CurseForge. docs/releasing.md explains it.

  release.py check [--tag v1.2.3]      version, CHANGELOG.md and tag agree
  release.py dry-run                   build every jar and show what would be uploaded, no keys needed
  release.py stage --jars DIR --out DIR   the same from jars that are already built
  release.py game-checks LOG           fail unless the in-game tests in this output really ran
  release.py publish --stage DIR --receipts FILE [--earlier DIR]   upload what `stage` prepared

Needs Python 3.11 and nothing else. The upload keys come from MODRINTH_TOKEN and CURSEFORGE_TOKEN.
"""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tomllib
import urllib.error
import urllib.parse
import urllib.request
import uuid
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
TARGETS = "build/release-targets.json"
MIN_GAME_CHECKS = 150  # the short check has about 230
VERSION = re.compile(r"\d+\.\d+\.\d+(-(alpha|beta|rc)\.\d+)?")
LOADER_NAMES = {"fabric": "Fabric", "neoforge": "NeoForge"}
# Mods a player has to install as well: mod ID -> (Modrinth project ID, CurseForge slug).
KNOWN_MODS = {"fabric-api": ("P7dR8mSH", "fabric-api")}
NOT_MODS = {"minecraft", "java", "fabricloader", "neoforge"}


class ReleaseError(Exception):
    """Something the person making the release has to fix. Nothing more was uploaded after it."""


class UploadUnknown(ReleaseError):
    """The site may or may not have taken the file."""


# ---- version, changelog and tag ---------------------------------------------------------------

def toml(path):
    return tomllib.loads(path.read_text(encoding="utf-8"))


def mod_versions(root):
    """Every place the mod's version is written, with what it says there."""
    found = {}
    for f in sorted(root.glob("*/stonecutter.properties.toml")):
        found[str(f.relative_to(root))] = toml(f)["mod"]["version"]
    core = re.search(r'^version = "([^"]+)"', (root / "core/build.gradle.kts").read_text(), re.M)
    found["core/build.gradle.kts"] = core[1] if core else "not found"
    return found


def changelog_sections(text):
    """CHANGELOG.md as [(heading, body)], newest first."""
    parts = re.split(r"^## +(.+?) *$", text, flags=re.M)
    return [(parts[i], parts[i + 1].strip()) for i in range(1, len(parts), 2)]


def check(root, tag=None):
    """Returns (version, change notes), or raises with everything that disagrees."""
    versions = mod_versions(root)
    version = next(iter(versions.values()))
    problems = []
    if len(set(versions.values())) > 1:
        problems.append("The version differs: " + ", ".join(f"{k} says {v}" for k, v in versions.items()))
    if not VERSION.fullmatch(version):
        problems.append(f"{version} isn't a version like 1.2.3 or 1.2.3-beta.1")
    sections = changelog_sections((root / "CHANGELOG.md").read_text(encoding="utf-8"))
    released = [s for s in sections if s[0].lower() != "unreleased"]
    top = released[0][0].split()[0] if released else "nothing"
    notes = released[0][1] if released else ""
    if top != version:
        problems.append(f"The newest version in CHANGELOG.md is {top}, but the mod's version is {version}")
    elif not notes:
        problems.append(f"CHANGELOG.md has no notes under {version}")
    if tag is not None:
        if tag != f"v{version}":
            problems.append(f"The tag is {tag}, but the mod's version is {version}, so the tag must be v{version}")
        if any(h.lower() == "unreleased" and body for h, body in sections):
            problems.append(f'CHANGELOG.md still has notes under "Unreleased". Move them under {version}')
    if problems:
        raise ReleaseError("\n".join(problems))
    return version, notes


# ---- what to upload ---------------------------------------------------------------------------

def read_jar(jar):
    """What a built jar says about itself: loader, mod ID, version, needed mods."""
    with zipfile.ZipFile(jar) as z:
        names = set(z.namelist())
        missing = {"LICENSE-tactile", "THIRD-PARTY.txt"} - names
        if missing:
            raise ReleaseError(f"{jar.name}: {', '.join(sorted(missing))} isn't in the jar")
        if "fabric.mod.json" in names:
            m = json.loads(z.read("fabric.mod.json"))
            if m.get("environment") != "client":
                raise ReleaseError(f"{jar.name}: fabric.mod.json doesn't say it's client-side only")
            return {"loader": "fabric", "id": m["id"], "name": m["name"], "version": m["version"],
                    "needs": sorted(set(m.get("depends", {})) - NOT_MODS),
                    "java": re.sub(r"\D", "", str(m["depends"]["java"]))}
        if "META-INF/neoforge.mods.toml" in names:
            m = tomllib.loads(z.read("META-INF/neoforge.mods.toml").decode())
            mod = m["mods"][0]
            deps = m.get("dependencies", {}).get(mod["modId"], [])
            return {"loader": "neoforge", "id": mod["modId"], "name": mod["displayName"], "version": mod["version"],
                    "needs": sorted({d["modId"] for d in deps if d.get("type", "required") == "required"} - NOT_MODS),
                    "java": ""}
    raise ReleaseError(f"{jar.name}: neither a Fabric nor a NeoForge mod")


def game_versions(root, target):
    """mod.mc_releases for one Stonecutter node, from its table or the shared settings.

    An empty list means the node is only there to be tested.
    """
    layer = (root / target["dir"]).parent.parent
    props = toml(layer / "stonecutter.properties.toml")
    node = target["node"]
    for table in (props.get(node, {}), props.get(node.split("-")[0], {}), props):
        found = table.get("mod", {}).get("mc_releases")
        if found is not None:
            return found
    raise ReleaseError(f"{target['path']}: no mod.mc_releases in {layer.name}/stonecutter.properties.toml")


def stage(root, jars, out, tag=None):
    """Copies the jars to out under their upload names and writes out/plan.json."""
    version, notes = check(root, tag)
    targets = json.loads((root / TARGETS).read_text())
    if not targets:
        raise ReleaseError("Stonecutter lists nothing to build")
    shutil.rmtree(out, ignore_errors=True)
    out.mkdir(parents=True)
    files, seen = [], {}
    for t in targets:
        mc = game_versions(root, t)
        if not mc:
            print(f"{t['path']} is only built and tested: its mod.mc_releases is empty")
            continue
        folder = jars / t["name"] if jars else root / t["dir"] / "build/libs"
        found = [j for j in sorted(folder.glob("*.jar")) if not re.search(r"-(sources|dev|javadoc|all)\.jar$", j.name)]
        if len(found) != 1:
            raise ReleaseError(f"{t['path']}: expected one mod jar in {folder}, found {[j.name for j in found]}")
        info = read_jar(found[0])
        if info["version"].split("+")[0] != version:
            raise ReleaseError(f"{found[0].name} is version {info['version']}, not {version}")
        unknown = [n for n in info["needs"] if n not in KNOWN_MODS]
        if unknown:
            raise ReleaseError(f"{t['path']} needs {unknown}. Add them to KNOWN_MODS in tools/release/release.py")
        loader = info["loader"]
        for v in mc:
            other = seen.setdefault((loader, v), t["path"])
            if other != t["path"]:
                raise ReleaseError(f"{other} and {t['path']} both say they're for Minecraft {v} on {loader}")
        base = t["node"].split("-")[0]
        name = f"{info['name'].lower().replace(' ', '-')}-{loader}-{version}+{base}.jar"
        shutil.copyfile(found[0], out / name)
        data = (out / name).read_bytes()
        channel = "alpha" if "-alpha" in version else "beta" if "-" in version else "release"
        number = f"{version}+{base}-{loader}"
        if len(number) > 32:
            raise ReleaseError(f"{number} is longer than the 32 characters Modrinth allows")
        title = f"{info['name']} {version} for Minecraft {', '.join(mc)} ({LOADER_NAMES[loader]})"
        files.append({
            "file": name, "target": t["path"], "bytes": len(data), "sha512": hashlib.sha512(data).hexdigest(),
            "game_tests": bool(t["gameTest"]),
            "modrinth": {
                "name": title, "version_number": number, "changelog": notes, "game_versions": mc,
                "version_type": channel, "loaders": [loader], "featured": False, "environment": "client_only",
                "dependencies": [{"project_id": KNOWN_MODS[n][0], "dependency_type": "required"} for n in info["needs"]],
                "file_parts": ["file"], "primary_file": "file"},
            "curseforge": {
                "displayName": title, "changelog": notes, "changelogType": "markdown", "releaseType": channel,
                "gameVersionNames": mc + [LOADER_NAMES[loader], "Client"] + ([f"Java {info['java']}"] if info["java"] else []),
                **({"relations": {"projects": [{"slug": KNOWN_MODS[n][1], "type": "requiredDependency"}
                                               for n in info["needs"]]}} if info["needs"] else {})},
        })
    if not files:
        raise ReleaseError("Every mod.mc_releases is empty, so there is nothing to release")
    plan = {"version": version, "notes": notes, "files": files}
    (out / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    return plan


def describe(plan):
    """The plan in Markdown, for the terminal and GitHub's run page."""
    lines = [f"## Release {plan['version']}: {len(plan['files'])} jar(s) for each site", "",
             "| File | Size | Minecraft | Loader | Runs on | Also needs | Channel | In-game tests |",
             "|---|---|---|---|---|---|---|---|"]
    for f in plan["files"]:
        m = f["modrinth"]
        needs = [r["slug"] for r in f["curseforge"].get("relations", {}).get("projects", [])]
        lines.append(f"| {f['file']} | {f['bytes'] / 1e6:.1f} MB | {', '.join(m['game_versions'])} | {m['loaders'][0]} "
                     f"| client only | {', '.join(needs) or 'nothing'} | {m['version_type']} | {'yes' if f['game_tests'] else '**none for this one**'} |")
    lines += ["", "### Change notes", "", plan["notes"], "", "### Exactly what each site is sent", ""]
    for f in plan["files"]:
        for site in ("modrinth", "curseforge"):
            shown = {**f[site], "changelog": "(the change notes above)"}
            if site == "modrinth":
                shown = {"project_id": "(MODRINTH_PROJECT)", **shown}
            lines += [f"{site}, `{f['file']}`:", "```json", json.dumps(shown, indent=2), "```"]
    return "\n".join(lines) + "\n"


# ---- uploading --------------------------------------------------------------------------------

class NoRedirects(urllib.request.HTTPRedirectHandler):
    """urllib would pass the key on to wherever a redirect points."""

    def redirect_request(self, *args):
        return None


class Site:
    def __init__(self, base, headers, secret):
        host = urllib.parse.urlparse(base)
        if host.scheme != "https" and host.hostname != "127.0.0.1":
            raise ReleaseError("Keys are only sent over https")
        self.base, self.headers, self.secret = base, headers, secret
        self.opener = urllib.request.build_opener(NoRedirects)

    def call(self, path, body=None, content_type=None):
        """Returns the reply's JSON. A 4xx means the site refused it; anything else that fails is unknown."""
        headers = {**self.headers, "Accept": "application/json", **({"Content-Type": content_type} if content_type else {})}
        request = urllib.request.Request(self.base + path, data=body, headers=headers)
        where = path.split("?")[0]
        try:
            with self.opener.open(request, timeout=120) as reply:
                return json.loads(reply.read())
        except urllib.error.HTTPError as e:
            detail = e.read(600).decode("utf-8", "replace").replace(self.secret, "***")
            kind = ReleaseError if 300 <= e.code < 500 and e.code != 408 else UploadUnknown
            raise kind(f"{where} answered {e.code}: {detail}") from None
        except (OSError, ValueError) as e:
            raise UploadUnknown(f"{where}: no clear answer ({type(e).__name__})") from None

    def upload(self, path, json_part, metadata, file):
        boundary = uuid.uuid4().hex
        head = (f'--{boundary}\r\nContent-Disposition: form-data; name="{json_part}"\r\n'
                f"Content-Type: application/json\r\n\r\n{json.dumps(metadata)}\r\n"
                f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{file.name}"\r\n'
                f"Content-Type: application/java-archive\r\n\r\n").encode()
        body = head + file.read_bytes() + f"\r\n--{boundary}--\r\n".encode()
        return self.call(path, body, f"multipart/form-data; boundary={boundary}")


class Modrinth(Site):
    name = "modrinth"

    def __init__(self, token, project, version):
        super().__init__(os.environ.get("MODRINTH_API", "https://api.modrinth.com/v2"),
                         {"Authorization": token, "User-Agent": f"Aplite36/tactile/{version} (release upload)"}, token)
        self.project = project

    def prepare(self, plan):
        """Finds the project and what it already has. Uploads nothing."""
        self.project_id = self.call(f"/project/{self.project}")["id"]
        known = {v["version"] for v in self.call("/tag/game_version")}
        for f in plan["files"]:
            missing = [v for v in f["modrinth"]["game_versions"] if v not in known]
            if missing:
                raise ReleaseError(f"Modrinth doesn't know Minecraft {missing}")
        there = {v["version_number"]: v for v in self.call(f"/project/{self.project}/version?include_changelog=false")}
        self.done = set()
        for f in plan["files"]:
            old = there.get(f["modrinth"]["version_number"])
            if old is None:
                continue
            if f["sha512"] not in [x["hashes"]["sha512"] for x in old["files"]]:
                raise ReleaseError(f"Modrinth already has a different {old['version_number']}. Release a new version number instead")
            self.done.add(f["file"])

    def send(self, f, path):
        return self.upload("/version", "data", {"project_id": self.project_id, **f["modrinth"]}, path)["id"]


class CurseForge(Site):
    name = "curseforge"

    def __init__(self, token, project, already):
        super().__init__(os.environ.get("CURSEFORGE_API", "https://minecraft.curseforge.com"),
                         {"X-Api-Token": token, "User-Agent": "Aplite36/tactile (release upload)"}, token)
        if not project.isdigit():
            raise ReleaseError("CURSEFORGE_PROJECT must be the project's number")
        self.project, self.done = project, set(already)

    def prepare(self, plan):
        """Checks the key and the version names. The upload API can't list files, so receipts say what's there."""
        known = {v["name"] for v in self.call("/api/game/versions")}
        for f in plan["files"]:
            names = f["curseforge"]["gameVersionNames"]
            missing = [n for n in names if n not in known]
            if [n for n in missing if not n.startswith("Java ")]:
                raise ReleaseError(f"CurseForge doesn't know {missing}")
            f["curseforge"]["gameVersionNames"] = [n for n in names if n in known]

    def send(self, f, path):
        return self.upload(f"/api/projects/{self.project}/upload-file", "metadata", f["curseforge"], path)["id"]


def setting(name):
    value = os.environ.get(name, "").strip()
    if not value:
        raise ReleaseError(f"{name} isn't set. See docs/releasing.md")
    return value


def publish(folder, receipts_path, earlier=None):
    """Checks both sites first, then uploads. Returns the problems, empty if everything is up.

    Writes what went up to receipts_path. Receipts under earlier come from earlier tries of the same run.
    """
    if os.environ.get("PUBLISH_ENABLED") != "true":
        raise ReleaseError('Uploads are off: PUBLISH_ENABLED isn\'t exactly "true"')
    plan = json.loads((folder / "plan.json").read_text(encoding="utf-8"))
    for f in plan["files"]:
        if hashlib.sha512((folder / f["file"]).read_bytes()).hexdigest() != f["sha512"]:
            raise ReleaseError(f"{f['file']} changed since it was tested")
    receipts = {}
    for old in sorted(earlier.rglob("*.json")) if earlier else []:
        for site, uploaded in json.loads(old.read_text()).items():
            receipts.setdefault(site, {}).update(uploaded)
    names = {f["file"] for f in plan["files"]}
    by_hand = {n for n in re.split(r"[,\s]+", os.environ.get("CURSEFORGE_ALREADY_UPLOADED", "")) if n}
    have = receipts.get("curseforge", {})
    for f in plan["files"]:
        if f["file"] in have and have[f["file"]]["sha512"] != f["sha512"]:
            raise ReleaseError(f"CurseForge already has a different {f['file']}. Release a new version number instead")
    sites = [Modrinth(setting("MODRINTH_TOKEN"), setting("MODRINTH_PROJECT"), plan["version"]),
             CurseForge(setting("CURSEFORGE_TOKEN"), setting("CURSEFORGE_PROJECT"), set(have) | (by_hand & names))]
    for site in sites:
        site.prepare(plan)
        print(f"{site.name}: ready, {len(site.done)} of {len(names)} already there")
    problems = []
    for site in sites:
        for f in plan["files"]:
            if f["file"] in site.done:
                print(f"{site.name}: {f['file']} is already there, skipped")
                continue
            try:
                uploaded = site.send(f, folder / f["file"])
            except ReleaseError as e:
                problems.append(f"{site.name}: {f['file']} failed. {e}")
                if isinstance(e, UploadUnknown) and site.name == "curseforge":
                    problems.append(f"  It may be there all the same. Open the project's Files page before you run this again. "
                                    f"If the file is listed, set CURSEFORGE_ALREADY_UPLOADED to {f['file']} first")
                break  # the rest would most likely fail the same way
            receipts.setdefault(site.name, {})[f["file"]] = {"id": uploaded, "sha512": f["sha512"]}
            receipts_path.write_text(json.dumps(receipts, indent=2) + "\n")
            print(f"{site.name}: uploaded {f['file']}, id {uploaded}")
    return problems


def game_checks(log):
    """How many in-game checks passed, read from the test run's output.

    Without a graphics driver the game closes before any test and Gradle still reports success.
    """
    passed = log.read_text(encoding="utf-8", errors="replace").count("[tactile-gametest] ok:")
    if passed < MIN_GAME_CHECKS:
        raise ReleaseError(f"{passed} in-game checks ran, and at least {MIN_GAME_CHECKS} have to. "
                           "Look for a game that never started or test classes that are missing")
    return passed


def summary(text):
    print(text)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as f:
            f.write(text + "\n")


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = p.add_subparsers(dest="command", required=True)
    for name in ("check", "dry-run", "stage"):
        sub.add_parser(name).add_argument("--tag")
    sub.choices["stage"].add_argument("--jars", type=Path, required=True)
    sub.choices["stage"].add_argument("--out", type=Path, required=True)
    sub.add_parser("game-checks").add_argument("log", type=Path)
    up = sub.add_parser("publish")
    up.add_argument("--stage", type=Path, required=True)
    up.add_argument("--receipts", type=Path, required=True)
    up.add_argument("--earlier", type=Path)
    a = p.parse_args()
    try:
        if a.command == "check":
            print("Version, change notes" + (" and tag" if a.tag else "") + " agree: " + check(ROOT, a.tag)[0])
        elif a.command == "dry-run":
            check(ROOT, a.tag)
            gradle = str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew"))
            subprocess.run([gradle, "-q", "releaseTargets"], cwd=ROOT, check=True)
            targets = json.loads((ROOT / TARGETS).read_text())
            subprocess.run([gradle, "-q", ":core:test"] + [t["path"] + ":build" for t in targets], cwd=ROOT, check=True)
            summary(describe(stage(ROOT, None, ROOT / "build/release", a.tag)))
            print("Nothing was uploaded. The jars and plan.json are in build/release. The in-game tests did not run.")
        elif a.command == "game-checks":
            print(f"{game_checks(a.log)} in-game checks passed")
        elif a.command == "stage":
            summary(describe(stage(ROOT, a.jars, a.out, a.tag)))
        else:
            problems = publish(a.stage, a.receipts, a.earlier)
            if problems:
                raise ReleaseError("\n".join(problems) + "\nFix this, then press Re-run failed jobs. "
                                                         "Files that are already up are skipped")
            summary("Every jar is on both sites.")
    except ReleaseError as e:
        summary(f"Stopped: {e}")
        return 1
    except subprocess.CalledProcessError as e:
        print("Stopped: the build failed")
        return e.returncode
    return 0


if __name__ == "__main__":
    sys.exit(main())
