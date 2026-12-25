# Pad4Droid 1.0 — signed first public builds

Choose **one** edition. Both are signed with the same project certificate and use the same Android package ID (`br.com.padstudio`), so one installs over the other if Android accepts the signature and version.

- [Full APK](https://github.com/crlx7/Pad4Droid/raw/refs/heads/main/downloads/Pad4Droid-1.0.apk): includes the optional event-only accessibility fallback for per-app light rules and the direct battery optimization request.
- [Essential APK](https://github.com/crlx7/Pad4Droid/raw/refs/heads/main/downloads/Pad4Droid-1.0-essencial.apk): omits those two features, with usage access available for app rules. Choose this edition if you do not need the extra permissions.
- [SHA-256 checksums](SHA256SUMS.txt)

The certificate SHA-256 fingerprint (same as the previously distributed PadStudio builds):

```text
ec655a48ec04c5a75dc9955fb5306387fc6c62938bf8d64d42d96af91dc3fd1d
```

Verify an APK with Android SDK Build Tools:

```sh
apksigner verify --print-certs Pad4Droid-1.0.apk
sha256sum -c SHA256SUMS.txt
```

These builds are digitally signed and the corresponding source is in this repository. Both APKs were compiled, signature-verified and checked for the manifest permissions; the software tests use simulated inputs. They have not been independently security-audited or verified across physical controllers. RGB hardware behavior is experimental. Open source and a digital signature help users inspect and verify provenance but do not prove that software is safe.

Keep Play Protect enabled. If it flags an APK, do not bypass the warning blindly; report the exact warning to the project and request an official review if it appears to be a false positive. See [Installation](../docs/INSTALLATION.md).
