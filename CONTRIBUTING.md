# Contributing

Thanks for your interest in improving **Motion Cues**! This document describes how to build the app and how changes flow from an idea to a release.

## Building and testing

Install JDK 17 or later and the Android SDK with platform 37.2, and set `sdk.dir` in `local.properties`.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Released APKs carry a key that is not in the repository. Your own builds use your debug key, so uninstall the released app before installing one of them. To sign with your own key, create `keystore.properties` at the root with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.

Sensors and overlays behave differently between phones. Say in the pull request which phone and Android version you tried.

Every new text goes into both `values/strings.xml` and `values-pt/strings.xml`.

## Workflow (GitHub Flow)

1. Open (or pick) an issue describing the change.
2. Create a branch from an up-to-date `main`:

   ```sh
   git switch main && git pull
   git switch -c <type>/<short-description>   # e.g. feat/dot-shapes, fix/42-dots-after-rotation
   ```

3. Commit using [Conventional Commits](https://www.conventionalcommits.org/).
4. Push the branch and open a pull request into `main`, filling in the PR template.
5. Wait for CI to pass, then **squash-merge**. The branch is deleted automatically.

Direct pushes to `main` are not allowed.

## Branch names

`<type>/<short-kebab-description>` where `type` is one of
`feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `build`, `ci`, `chore`, `revert`.
An issue number may follow the type: `fix/42-dots-after-rotation`.

## Commit messages and PR titles

```text
<type>(<optional scope>): <imperative summary>

<optional body: what and why>

<optional footer: BREAKING CHANGE: ..., Closes #123>
```

Examples:

- `feat(pattern): add a denser pattern`
- `fix(overlay): keep the dots after a rotation`
- `feat!: require Android 12`

The PR title becomes the squash commit on `main`, so it must follow the same format.

## Versioning and releases

This project follows [Semantic Versioning](https://semver.org/) and releases are automated
with [release-please](https://github.com/googleapis/release-please):

| Commit type                         | Version bump |
| ----------------------------------- | ------------ |
| `fix`, `perf`                       | PATCH        |
| `feat`                              | MINOR        |
| `!` or `BREAKING CHANGE:` footer    | MAJOR (MINOR while in 0.x) |
| `docs`, `chore`, `ci`, `test`, ...  | none         |

release-please keeps a **release PR** open with the next version and the generated
`CHANGELOG.md`. Merging that PR creates the `vX.Y.Z` tag and a draft GitHub Release. The maintainer
then runs `./release.sh`, which builds, signs and checks `motion-cues.apk` from the tag and publishes the
draft ([ADR 2](docs/adr/0002-sign-releases-locally.md)). `RELEASE_DRY_RUN=1 ./release.sh` publishes nothing.
Never edit versions or the changelog by hand.

## Code style

- Code, comments and documentation are written in English.
- Comments explain *why*; public APIs are documented.
- Formatting and linting run in CI; run them locally before pushing.

## Privacy and secrets

Never commit secrets, keystores, `keystore.properties`, `local.properties`, personal data or AI
assistant files. Do not post screenshots of your own phone or full `adb logcat` output, which can
show private data. Secret scanning runs on every push and PR.
