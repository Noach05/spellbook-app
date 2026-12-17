# CI/CD

The pipeline is `.github/workflows/pipeline.yml` and runs on GitHub Actions.

| Step | What it does | When |
| --- | --- | --- |
| Android app | Stops if private rules are in the repository. Tests `core` (also as JavaScript), measures coverage, builds the app with only the SRD | Every push to main and every pull request |
| Backend | JUnit tests and coverage, builds the jar | Same |
| Web app | Builds the rules logic as JavaScript (`npm run core`), tests and coverage, builds the web version | Same |
| Put online | Puts the web version on GitHub Pages | Every push to main, once the web app step passes |
| SonarQube | Scans all code and waits for the quality gate. A failed gate stops the pipeline | Same, once `SONAR_TOKEN` is set |
| Docker image | Builds the web version, starts it, checks the page, the API and that only the SRD is inside, then publishes it | Pull requests build and check only. Main publishes `edge` |
| Release | Publishes the image with its version number and makes a GitHub release with the changes | A tag like `v0.17.0` |

The image holds the PWA and the backend, not the Android app: an Android app runs on a phone and can't be hosted. The app is
built to prove that it compiles, but the APK is not published, because the import from D&D Beyond needs permission first.

## The website (GitHub Pages)
Address: https://noach05.github.io/spellbook-app/

GitHub Pages can only serve files, so this version runs without the backend. `npm run build:pages` packs the SRD rules into
`rules.json`, the rules logic of the Android app runs in the browser as JavaScript, and characters and homebrew are saved in the visitor's own browser (`pwa/src/api.js`). So there is no login to build, but
characters don't move between devices and are gone when the browser data is cleared. The site is public, also when the
repository is private: the build only ever uses `rules/srd`, and the pipeline checks that.

**Turn it on once:** on GitHub, Settings → Pages → Source: **GitHub Actions**. A private repository needs GitHub Pro for this.
Then run the pipeline again.

## Set up once
1. **SonarQube Cloud:** sign in with GitHub on https://sonarcloud.io and import this repository. The free plan covers private projects up to 50,000 lines.
2. Compare the organization and project key there with `sonar-project.properties`.
3. In the project's Administration → Analysis Method, turn off Automatic Analysis: the pipeline does the scan.
4. Make a token in your SonarQube account and save it on GitHub as the secret `SONAR_TOKEN` (Settings → Secrets and variables → Actions). Never put it in a file.
5. Optional: protect `main` (Settings → Branches) so that it needs a pull request and a passed pipeline. For a private repository this needs GitHub Pro, which is free for students through the Student Developer Pack.

Until step 4 is done, the SonarQube step is skipped with a warning and the rest works.

## Working with it
- **Change:** make a branch, open a pull request, wait for the pipeline, merge.
- **Release:** raise `versionCode` and `versionName` in `android/app/build.gradle.kts`, update `HANDOVER.md`, then `git tag v0.17.0` and `git push origin v0.17.0`.
- **Roll back:** run the image of an earlier version.

## Run the web version
Needs Docker Desktop. `docker compose up --build`, then http://localhost:8080. Characters are kept in a Docker volume.
A published version: `docker run -p 127.0.0.1:8080:8080 ghcr.io/noach05/spellbook-app:0.17.0` (for a private package, log in with `docker login ghcr.io` first).

## Hosting the Docker image
This is only needed for the version with the backend. The image runs on any host that takes Docker containers. There is **no login**: everyone who can reach it can read, change and
delete all characters. Add a login, or put it behind one, before it goes on the internet for more than a demo.

| Option | For | Against |
| --- | --- | --- |
| Own computer (now) | Free, nothing to set up | Only there while the computer is on |
| Render, free plan | Simple, runs a Docker image | Sleeps after 15 minutes, and loses saved characters every time it does |
| Azure for Students | $100 credit, no credit card | More to learn; watch the credit |

Checked on 2026-12-16 on the providers' own pages.

## Choices and limits
- **GitHub Actions** because the code is already on GitHub, so there is no server to maintain.
- **SonarQube Cloud** instead of an own SonarQube server, because that would need hosting too.
- **GitHub Pages** for the website, because it is free, needs no server and no login. The site goes online automatically (continuous deployment). The Docker image is only delivered: nothing installs it on a server.
- The website only waits for the web app step, not for SonarQube. To make it wait, change `needs: pwa` to `needs: quality` in the `pages` job.
- 30 or so of the 247 `core` tests need the private rules and are skipped on GitHub. Run `gradlew :core:test` on your own computer before a release.
- The screens (`android/app`, the `.jsx` files) and the scripts in `tools/` have no automated tests. They are scanned, but left out of the coverage number.
- The quality gate asks for 80% coverage on new code and an A for reliability. Coverage of the rules logic comes from the Kotlin tests on the JVM (JaCoCo); tests that only run in the web version don't count for it, so give new logic in `android/core` a Kotlin test.
