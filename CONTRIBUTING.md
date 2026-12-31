# Contributing

## Workflow
Choose an issue with one clear outcome; read the related feature ID and acceptance criteria in [FEATURES](docs/FEATURES.md). Discuss behavior changes before implementation. Use a branch, focused commits, tests and a pull request describing rationale, evidence, screenshots for UI changes, limitations and migration impact.

## Development setup
Use the [README build commands](README.md#build) with the checked-in Gradle Wrapper and version catalog. Run `spotlessApply` through the wrapper to format Kotlin. When changing dependencies, append `--write-locks` to the README build command and review the generated lockfile diff. CI uses synthetic fixtures. Real-account exploratory tests require explicit tester consent and disposable profiles.

## Contributions
- Presets: submit structured data, upstream URL, pinned revision, source attribution, variant rationale, licenses and mapping tests. Do not submit keys, real IPs, private profile IDs or browsing histories.
- Translations: update Android resources, preserve placeholders and plural rules; no strings in code.
- Bug reports: version, device/OS, reproducible steps, expected/actual result and sanitized error codes. Never attach unredacted log exports.
- Reviews: prioritize privacy, role validation, data isolation, correct API behavior and accessibility.

## License
By contributing, you agree that your original contributions are licensed under the project's GPL-3.0 terms; confirm appropriate rights for third-party assets. Maintain notices and source attribution. No contributor agreement beyond documented repository policy is assumed. Security reports belong in [SECURITY.md](SECURITY.md).
