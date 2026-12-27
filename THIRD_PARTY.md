# Third-party components

## Bundled in the APK (arm64)
| File | Component | License |
|---|---|---|
| libproot.so, libproot-loader.so | PRoot | GPL-2.0-or-later |
| libtalloc.so | talloc | LGPL-3.0-or-later |

- Binaries taken from: UserLAnd-Assets-Support, release <TAG>
  https://github.com/CypherpunkArmory/UserLAnd-Assets-Support
- PRoot source: https://github.com/CypherpunkArmory/proot (commit <HASH>)
- talloc source: <URL of the matching version>
- Changes: renamed files; used patchelf to change the talloc library
  name from libtalloc.so.2 to libtalloc.so.

## Downloaded by the app, not bundled
Ubuntu Base and packages (XFCE, TigerVNC, noVNC, websockify),
each under its own license.

This project is not affiliated with or endorsed by Canonical or UserLAnd.
