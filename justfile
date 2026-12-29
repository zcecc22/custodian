# Custodian task runner. `just` lists the recipes.

set shell := ["bash", "-eu", "-o", "pipefail", "-c"]

default:
    @just --list

# Install the pre-commit hook that runs the invariant checks and gitleaks
hooks:
    ln -sf ../../tools/pre-commit.sh .git/hooks/pre-commit

# Debug build, unit tests, lint and the invariant checks (the gate from CLAUDE.md)
check:
    ./gradlew assembleDebug testDebugUnitTest lintDebug
    tools/check-invariants.sh

# Save screens as PNGs in app/build/screenshots, to review the design
screenshots:
    ./gradlew :app:testDebugUnitTest --tests '*ScreenshotTest*' -Pcustodian.screenshots
