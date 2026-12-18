# Box profiles

This fork tracks the TV boxes listed below. The profiles name each box without storing its IP address, serial number, Wi-Fi name or account details.

| Box | Profile | Theme recorded in this fork | Active device work |
|---|---|---|---|
| Friend's T9 box | [`t9.md`](t9.md) | No device theme recorded yet | None recorded here |
| Luqa box | [`luqa.md`](luqa.md) | [`family-gozo`](../themes/family-gozo/) | Football, inline weather and signed automatic launcher updates |

`main` contains the shared launcher and the profiles above. Branches are temporary development work rather than device identities, which keeps upstream fixes and shared launcher work in one reviewable history.

## Release channels

The signed `luqa-launcher-latest` release is for the Luqa box only. Its updater uses a Luqa-specific trust policy. Do not install this release on the T9 box.

Add a separate fixed release tag and updater policy for another box only after that physical box's package identity, signing certificate, configuration backup and recovery route have been verified. Keep device-specific updater policies separate.

## Keeping one source tree

The [sync workflow](../.github/workflows/sync-original.yml) checks [CleanYourTV](https://github.com/Gathin23/cleanyourtv) every 15 minutes. It preserves the profiles, theme, updater and companion apps. A conflicting change stops the sync for review. Build Weather and Football directly from `addons/weather` and `addons/gozo-football` on `main`.

Source sync does not install apps on a box. See the [remote-first review](remote-review.md) for physical checks.
