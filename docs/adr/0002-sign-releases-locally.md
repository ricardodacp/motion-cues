# 2. Sign releases locally, version them with release-please

- Status: accepted
- Date: 2026-12-30

## Context

Android only installs an update when it carries the same signing certificate as the installed app. A lost or leaked key would strand every copy.

## Decision

- release-please opens the release PR, raises `appVersion` in `app/build.gradle.kts`, writes the changelog, and creates the tag and a **draft** release.
- `versionCode` comes from the version (`major * 10000 + minor * 100 + patch`), so it always grows.
- The release key stays on the maintainer's machine, never in GitHub secrets. `release.sh` builds the tag there, checks the certificate, attaches the APK and publishes the draft.

## Consequences

- Each release needs one manual step after its PR is merged.
- `minor` and `patch` must stay below 100.
