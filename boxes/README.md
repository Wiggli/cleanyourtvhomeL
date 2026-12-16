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

## Keeping the Luqa build aligned with upstream

[Original CleanYourTV](https://github.com/Gathin23/cleanyourtv) is upstream of this fork. The existing [sync workflow](../.github/workflows/sync-original.yml) refreshes the shared fork and carries the whole `boxes/` directory forward. The Luqa source overlay is separate from the shared launcher and is not installed by synchronizing the fork.

| Target | Source overlay to apply to the synced fork | Scope |
|---|---|---|
| Luqa | [Weather and Football](patches/luqa-weather-football.patch) | Separate add-ons and Gozo theme caption preference |

Start with a clean, disposable worktree of current fork `main`. From its root, validate the Luqa patch:

```bash
git apply --check boxes/patches/luqa-weather-football.patch
```

If a check fails after an upstream change, refresh that patch against current fork `main` and rerun its Android tests before applying or shipping it. Apply the Luqa patch only in its own worktree. Source synchronization keeps the patch available on the current upstream base; it does not install it or change signing or update channels.

See the [remote-first review](remote-review.md) for design references and physical-box checks.
