#!/usr/bin/env bash
set -euo pipefail
repo="${GITHUB_REPOSITORY:?}"
sha="${SOURCE_SHA:?}"
branch="${SOURCE_BRANCH:?}"
[[ "$repo" == RussoTurissto/listamia-android ]]
[[ "$sha" =~ ^[a-f0-9]{40}$ && "$(git rev-parse HEAD)" == "$sha" ]]
[[ "$branch" =~ ^(development|release-approved)/([0-9]+\.[0-9]+\.[0-9]+)$ ]]
mode="${BASH_REMATCH[1]}"
target="${BASH_REMATCH[2]}"
declared="$(sed -nE 's/^[[:space:]]*versionName = .* \?: "([^"]+)"[[:space:]]*$/\1/p' app/build.gradle.kts)"
[[ "$declared" == "$target" ]]
# Globally increasing Android code, including a distinct code for stable.
code=$((1000 + GITHUB_RUN_NUMBER * 100 + GITHUB_RUN_ATTEMPT))
[[ "$GITHUB_RUN_ATTEMPT" -ge 1 && "$GITHUB_RUN_ATTEMPT" -lt 100 && "$code" -le 2100000000 ]]
if [[ "$mode" == development ]]; then
  # A permanent reservation ref prevents reuse even for failed/cancelled builds.
  prefix="refs/tags/build/$target/rc"
  refs="$(gh api "repos/$repo/git/matching-refs/tags/build/$target/rc")"
  last="$(jq -r --arg p "$prefix" '[.[] | .ref | select(startswith($p)) | ltrimstr($p) | select(test("^[1-9][0-9]*$")) | tonumber] | max // 0' <<< "$refs")"
  n=$((last+1))
  name="$target-rc$n"
  gh api --method POST "repos/$repo/git/refs" -f ref="$prefix$n" -f sha="$sha" >/dev/null
  approved=""
  kind=rc
else
  approval="release/approved-$target.json"
  test -f "$approval"
  if [[ ! -s "release/notes-$target.md" ]]; then
    echo "::error::Missing release notes: release/notes-$target.md"; exit 1
  fi
  approved="$(jq -er '.sha | select(test("^[a-f0-9]{40}$"))' "$approval")"
  run="$(jq -er '.run_id | tostring | select(test("^[1-9][0-9]*$"))' "$approval")"
  rc="$(jq -er '.version' "$approval")"
  oldcode="$(jq -er '.version_code | tostring | select(test("^[1-9][0-9]*$"))' "$approval")"
  [[ "$rc" == "$target"-rc* && "${rc##*-rc}" =~ ^[1-9][0-9]*$ && "$code" -gt "$oldcode" ]]
  # Approval must be a direct child, adding exactly one approval file.
  [[ "$(git rev-list --parents -n1 "$sha")" == "$sha $approved" ]]
  [[ "$(git diff --name-only "$approved" "$sha")" == "$approval" ]]
  [[ "$(git diff --diff-filter=A --name-only "$approved" "$sha")" == "$approval" ]]
  [[ "$(gh api "repos/$repo/git/ref/tags/build/$target/rc${rc##*-rc}" --jq '.object.sha')" == "$approved" ]]
  meta="$(gh api "repos/$repo/actions/runs/$run")"
  workflow="$(gh api "repos/$repo/actions/workflows/android.yml" --jq '.id')"
  jq -e --arg sha "$approved" --arg repo "$repo" --arg branch "development/$target" --argjson workflow "$workflow" '
    .head_sha==$sha and .head_repository.full_name==$repo and .head_branch==$branch and
    .workflow_id==$workflow and .status=="completed" and .conclusion=="success"
  ' <<< "$meta" >/dev/null
  jobs="$(gh api "repos/$repo/actions/runs/$run/jobs?filter=latest&per_page=100")"
  for job in "Unit tests and lint" "Android 30 instrumentation" "Android 35 instrumentation" "Build and verify permanently signed APK"; do
    jq -e --arg name "$job" 'any(.jobs[]; .name==$name and .conclusion=="success")' <<< "$jobs" >/dev/null
  done
  artifacts="$(gh api "repos/$repo/actions/runs/$run/artifacts?per_page=100")"
  artifact="$(jq -cer --arg name "listamia-$rc-signed-apk" '[.artifacts[]|select(.name==$name and .expired==false)] | if length==1 then .[0] else error("Approved RC artifact unavailable") end' <<< "$artifacts")"
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT
  gh api "repos/$repo/actions/artifacts/$(jq -r '.id' <<< "$artifact")/zip" > "$tmp/rc.zip"
  [[ "sha256:$(sha256sum "$tmp/rc.zip" | cut -d' ' -f1)" == "$(jq -r '.digest' <<< "$artifact")" ]]
  unzip -p "$tmp/rc.zip" "Listamia-$rc.apk" > "$tmp/rc.apk"
  aapt="$(find "$ANDROID_HOME/build-tools" -mindepth 2 -maxdepth 2 -type f -name aapt | sort -V | tail -1)"
  badging="$("$aapt" dump badging "$tmp/rc.apk" | sed -n '1p')"
  [[ "$badging" == "package: name='com.listamia.app' versionCode='$oldcode' versionName='$rc'"* ]]
  [[ "$(sha256sum "$tmp/rc.apk" | cut -d' ' -f1)" == "$(jq -er '.apk_sha256' "$approval")" ]]
  name="$target"
  kind=stable
fi
{
  echo "name=$name"
  echo "code=$code"
  echo "target=$target"
  echo "kind=$kind"
  echo "source_sha=$sha"
  echo "attempt=$GITHUB_RUN_ATTEMPT"
} >> "$GITHUB_OUTPUT"
echo "Prepared $name (versionCode $code), $kind, source $sha"
