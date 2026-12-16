# Box profiles

This fork tracks exactly three TV boxes. The profiles name each box without storing its IP address, serial number, Wi-Fi name or account details.

| Box | Profile | Theme recorded in this fork | Active device work |
|---|---|---|---|
| Friend's T9 box | [`t9.md`](t9.md) | No device theme recorded yet | None recorded here |
| Birżebbuġa box | [`birzebbuga.md`](birzebbuga.md) | No device theme recorded yet | Separate Stremio movie shelf pilot, not installed |
| Luqa box | [`luqa.md`](luqa.md) | [`family-gozo`](../themes/family-gozo/) | Football, inline weather and signed automatic launcher updates |

`main` contains the shared launcher and the three profiles above. Branches are temporary development work rather than device identities, which keeps upstream fixes and shared launcher work in one reviewable history.

## Release channels

The GitHub Releases count is the number of published device channels, not the number of boxes tracked in this repository. The current `luqa-launcher-latest` release is only for the Luqa box: it uses the signing identity verified against that installed launcher, and its updater has a Luqa-specific trust policy. It is not a universal three-box APK and must not be installed on the T9 or Birżebbuġa boxes.

Add a separate fixed release tag and updater policy for another box only after that physical box's package identity, signing certificate, configuration backup and recovery route have been verified. This can produce `t9-launcher-latest` and `birzebbuga-launcher-latest` channels later without splitting shared source into three long-lived branches.

## Keeping the two box builds aligned with upstream

[Original CleanYourTV](https://github.com/Gathin23/cleanyourtv) is upstream of this fork. The existing [sync workflow](../.github/workflows/sync-original.yml) refreshes the shared fork and carries the whole `boxes/` directory forward. The box patches below stay separate so the shared launcher and the working Luqa release do not pick up an untested device change.

| Target | Source overlay to apply to the synced fork | Scope |
|---|---|---|
| Luqa | [Weather and Football](patches/luqa-weather-football.patch) | Separate add-ons and Gozo theme caption preference |
| Birżebbuġa | [Stremio shelf pilot](patches/birzebbuga-stremio-pilot.patch) | Debug-only pilot with a distinct package, not a Home replacement |

Start with a clean, disposable worktree of current fork `main`. From its root, validate both patches independently:

```bash
git apply --check boxes/patches/luqa-weather-football.patch
git apply --check boxes/patches/birzebbuga-stremio-pilot.patch
```

If a check fails after an upstream change, refresh that patch against current fork `main` and rerun its Android tests before applying or shipping it. Apply only the target patch in its own worktree. Source synchronization keeps the patches available on the current upstream base; it does not install either patch or change any signing or update channel.

See the [remote-first review](remote-review.md) for design references and physical-box checks.
