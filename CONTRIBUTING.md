# Contributing to Kinemote Core

Thank you for your interest in contributing to **Kinemote Core**!

## Development Setup

1. Install **JDK 21** (e.g., Eclipse Temurin 21).
2. Clone the repository and build with the included Gradle wrapper:

```bash
./gradlew build
# Windows:
.\gradlew.bat build
```

## Coding Guidelines

- **Java 21:** Use modern Java 21 features cleanly and keep compiler warnings (`-Xlint:all`) to a minimum.
- **Folia Safety:** Never assume a single global main thread. Route all entity, region, and async tasks through `com.suebern.kinemote.sched.Sched`.
- **Localization:** User-facing messages should go through `Lang.tr(...)` with keys maintained in `src/main/resources/lang/en.yml` and `es.yml`.
- **Packet Rendering:** Keep `DisplayRig` and `Wire` free of real world entities; bundle per-tick viewer updates into a single `ClientboundBundlePacket`.
- **Comments:** Write comments in English explaining *why* a decision exists, not just *what* the line does.

## Pull Requests

1. Fork the repository and create a feature or bugfix branch.
2. Verify `./gradlew build` succeeds with zero errors.
3. Open a pull request describing the change, motivation, and how you tested it on Paper/Folia 1.21.5.

## License

By contributing to Kinemote Core, you agree that your contributions will be licensed under the **GNU General Public License v3.0 (GPL-3.0)**.
