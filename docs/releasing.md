# How to release Tactile

One GitHub release builds and tests every Minecraft version and loader.
If the core tests and a short in-game check pass and the owner approves, each jar goes to Modrinth and CurseForge.
Nothing is uploaded by a normal push or a pull request.

Uploads are off until you finish parts 1 to 4. You do those parts once. After that, use part 5.

## 1. Get the repository ready

1. Make sure `main` holds the code you want to release.
2. Make the repository public. Go to Settings, General, Danger Zone, "Change repository visibility".
   On a free GitHub account, required reviewers only work in public repositories.

   Before you do this, check that the files and the full history hold nothing private. Everyone can read them afterwards.

## 2. Make the two project pages

### Modrinth

1. Make an account on [modrinth.com](https://modrinth.com) and turn on two-factor sign-in.
2. Read the [content rules](https://modrinth.com/legal/rules), including the part about AI.
3. Choose the plus button, then "New project". Pick the name and the address, such as `tactile`.
4. Fill in the summary, description, icon and licence. The licence is MPL-2.0.
5. Set the environment to client-side only.
6. Add the disclosures that apply, such as AI-generated content.
7. Leave the project as a draft. You send it for review in part 6, after the first upload.
8. Copy the project ID. It is in the three-dot menu on the project page.

### CurseForge

1. Make an account and sign in at [authors.curseforge.com](https://authors.curseforge.com).
2. Create a project for Minecraft, in the class "Mods".
3. Fill in the name, summary, description, a 400 by 400 pixel avatar, and the licence.
4. Copy the project ID. It is the number on the project page, under "About project".

## 3. Get the two keys

A key lets anyone who has it upload files in your name. Never put one in a file, a chat or an issue.

### Modrinth key

1. Open [modrinth.com/settings/pats](https://modrinth.com/settings/pats) and create a personal access token.
2. Name it `tactile releases`.
3. Allow only these: create versions, read versions, read projects.
4. Pick an end date, for example one year away. Put a reminder in your calendar.
5. Copy the token. Modrinth shows it once.

### CurseForge key

1. Open [the API tokens page](https://authors.curseforge.com/#/settings/api-tokens).
2. Create a token named `tactile releases` and copy it. CurseForge has no permissions to choose.

## 4. Switch uploads on in GitHub

### The environment, which asks for your approval

1. In the repository, open Settings, Environments, "New environment". Name it `publish`.
2. Tick "Required reviewers", add yourself, and save. Leave "Prevent self-review" off, or you can't approve your own release.
3. Untick "Allow administrators to bypass configured protection rules".
4. Under "Deployment branches and tags", choose "Selected branches and tags". Add a tag rule: `v*`.
5. Under "Environment secrets", add `MODRINTH_TOKEN` and paste the Modrinth key.
6. Add `CURSEFORGE_TOKEN` and paste the CurseForge key.

Add the keys to this environment only, not to the repository's own secrets.
GitHub then hands them only to a job you approved, and never to a pull request.

### The variables

1. Open Settings, "Secrets and variables", Actions, and the "Variables" tab.
2. Add these repository variables:

| Name | Value |
|---|---|
| `MODRINTH_PROJECT` | the Modrinth project ID |
| `CURSEFORGE_PROJECT` | the CurseForge project number |
| `PUBLISH_ENABLED` | `true`, in small letters |

To switch uploads off again, change `PUBLISH_ENABLED` to `false`.

## 5. Make a release

1. Choose the new version number, for example `0.2.0`.
2. Write it as `mod.version` in `fabric/stonecutter.properties.toml` and as `version` in `core/build.gradle.kts`.
   If another loader has its own `stonecutter.properties.toml`, change it there too.
3. Add a `## 0.2.0` section at the top of `CHANGELOG.md`. Both sites show these notes to players.
4. Run `python3 tools/release/release.py check`. It says if a number doesn't match.
5. Push to `main`. Then, on GitHub, open Actions, build, "Run workflow". It plays every in-game test on the main version.
6. Do a dry run. On GitHub, open Actions, Release, "Run workflow". It uploads nothing.
7. Open the finished run. Read the summary: the file names, Minecraft versions, loaders and notes.
8. Open Releases, "Draft a new release". Create the tag `v0.2.0` on `main` and publish the release.
9. Open Actions and the new Release run. Wait until it has built and tested everything.
10. Read the summary again. Then choose "Review deployments", tick `publish`, and choose "Approve and deploy".
11. Look at both project pages and check that every file is there.

A version such as `0.2.0-beta.1` goes up as a beta. `-alpha` works the same way. `-rc` counts as a beta.

To see the dry run on your own computer, run `python3 tools/release/release.py dry-run`. It needs no keys.

## 6. The first release only

1. On Modrinth, open the project and send it for review.
2. CurseForge checks a new project by itself once it has a file.
3. Wait. CurseForge says up to a few work days. Modrinth can take weeks.

It isn't confirmed that CurseForge takes an upload from the workflow before it approves a new project.
If it refuses the first one, do this:

1. Open the workflow run and download the artifact named `release`.
2. Upload each jar by hand on the CurseForge page, with the details from the summary.
3. Add the repository variable `CURSEFORGE_ALREADY_UPLOADED` with the names of those files, separated by commas.
4. Choose "Re-run failed jobs".
5. Delete the variable after the run has passed.

## 7. If something goes wrong

### A test fails

Nothing was uploaded. Fix the problem, push, delete the GitHub release and its tag, and make them again.

### One site fails halfway

The run turns red and says which file failed and why. The other site still gets its files.

1. Read the message in the summary and fix the cause. An expired key needs a new token in the `publish` environment.
2. Open the same run and choose "Re-run failed jobs". Don't make a new release.
3. Approve it again. Files that are already up are skipped.

### The message says a file may be there all the same

The site didn't answer clearly.

- **Modrinth.** Choose "Re-run failed jobs". The script asks Modrinth what it already has.
- **CurseForge.** Open the project's Files page first.
  1. If the file isn't there, choose "Re-run failed jobs".
  2. If the file is there, add the variable `CURSEFORGE_ALREADY_UPLOADED` with its file name. Then re-run, and delete the variable after.

"Re-run failed jobs" works for 30 days after the first run.

### A bad version is already up

Don't replace the file. Release a higher version number with the fix.
Then hide or archive the bad version on both sites.

### A key leaked

1. Delete the token on the site that made it.
2. Make a new one and replace the secret in the `publish` environment.
3. Check both project pages for files you didn't upload.

## New Minecraft versions and loaders

The workflow asks Stonecutter which versions and loaders exist, so new ones join by themselves.
Each needs in-game tests. A release stops if fewer than 150 in-game checks ran for any of them.
Each also needs `mod.mc_releases` in its `stonecutter.properties.toml`, with the Minecraft versions it supports.
If the script stops with "Add them to KNOWN_MODS", the jar needs a mod it doesn't know yet. Add it in `tools/release/release.py`.
