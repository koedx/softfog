# softfog

Shared Android core for SoftFog apps: the in-app updater (stable and dev channels, small
patches or the whole APK, checked against GitHub's SHA-256), the About screen and the open-source licences
screen. MIT licensed, copyright SoftFog Studios.

- `core/`: the Android library (`app.softfog:core`, package `app.softfog.core`).
- `sample/`: a minimal app CI builds against the library; never released.
- `spec/`: the design (start at `spec/00-index.md`).

## Using it in an app

Add this repository as a git submodule at `softfog/`, include it as a composite build and depend
on `app.softfog:core` (spec `01-config.md`):

```kotlin
// settings.gradle.kts
includeBuild("softfog")

// app/build.gradle.kts
dependencies { implementation("app.softfog:core") }
```

Then call `SoftFog.init(this, SoftFogConfig(...))` from `Application.onCreate` and show
`AboutScreen` from Settings → About (or ⋮ → About). CI must check out submodules, and a fresh
clone needs `git submodule update --init` once.

Release conventions (tags, digests, promotion) are shared with apkdelta: see
[koedx/apkdelta docs/design.md](https://github.com/koedx/apkdelta/blob/main/docs/design.md#release-conventions).
