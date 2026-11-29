---
name: "ci-cd-pipelines"
description: "Expertise in GitHub Actions workflows, Jib container publishing, Qodana, SonarQube, OSV Scanner, and Writerside doc builds. Use when creating or updating CI/CD pipelines and static analysis configs."
---
# CI/CD Pipelines & Static Analysis

## When to Use
- Modifying or adding GitHub Actions workflows in `.github/workflows/`.
- Updating container image build/publish settings (Maven Jib `-Ppublish-image`).
- Configuring static analysis, dependency vulnerability scanning, or documentation CI (`qodana.yaml`, `sonarqube.yml`, `osv-scanner.yml`, `writerside.yml`).

## Existing Workflows & Configs
- `.github/workflows/build-and-publish.yaml`: Tag-triggered build & publish pipeline using Temurin Java 27, Node 22 (`npm run --prefix website build-production`), and `./mvnw --batch-mode --no-transfer-progress package -Ppublish-image -DskipTests`.
- `.github/workflows/sonarqube.yml`: Code quality and coverage analysis.
- `.github/workflows/osv-scanner.yml`: Dependency vulnerability scanning.
- `.github/workflows/writerside.yml`: Automated documentation build/check for `docs/Writerside/`.
- `.github/workflows/junie.yml`, `labeler.yml`, `contributors.yml`: Repository automation.

## Pipeline Standards
- **Pin Action Versions by Commit SHA**: Always reference third-party GitHub Actions by full commit SHA with a version comment (e.g., `actions/checkout@<sha> # v7.0.1`).
- **Toolchain Alignment**: Keep CI Java version (`27`, `temurin`) and Node version (`22`) aligned with `pom.xml` and `website/package.json`.
- **Cache Discipline**: Cache Maven dependencies (`**/pom.xml`), Jib layers (`~/.cache/google-cloud-tools-java/jib`), and npm (`website/package-lock.json`).
- **Secrets**: Pass credentials (`DOCKER_USERNAME`, `DOCKER_PASSWORD`, etc.) exclusively via `${{ secrets.* }}`—never echo or hardcode tokens.
- **Least Privilege**: Grant minimal `permissions:` on workflow jobs.
