#!/usr/bin/env bash
# Merge upstream's android/ (and the shared fixtures Android tests read) into
# this repository. Run on a branch, resolve conflicts by hand, then test.
set -euo pipefail
cd "$(dirname "$0")/.."

if ! git remote get-url upstream >/dev/null 2>&1; then
  git remote add upstream https://github.com/tiann/hapi.git
fi

git fetch upstream main

echo "==> merging upstream android/ via git subtree"
if ! git subtree pull --prefix=android upstream main --squash \
  -m "chore(upstream): sync android from tiann/hapi"; then
  cat <<'MSG'
subtree merge failed. Resolve conflicts in android/, then:
  git add android && git commit
If git says the subtree was never added, initialize it once on a scratch
branch with:
  git subtree add --prefix=android upstream main --squash
and cherry-pick the result; do not overwrite local customization blindly.
MSG
  exit 1
fi

echo "==> refreshing Android test fixtures"
git checkout upstream/main -- shared/fixtures shared/src/sessionJobs.fixtures.json shared/src/sessionJobs.ts 2>/dev/null || true

echo "==> done. Run:"
echo "  cd android && ./gradlew :core:protocol:test :core:data:testDebugUnitTest :app:testDebugUnitTest"
