#!/usr/bin/env bash
set -euo pipefail
repo="${GITHUB_REPOSITORY:?}"
head="${SOURCE_SHA:?}"
[[ "$repo" == RussoTurissto/listamia-android && "$(git rev-parse HEAD)" == "$head" ]]
[[ "$GITHUB_HEAD_REF" =~ ^release-recovery/([0-9]+\.[0-9]+\.[0-9]+)$ ]]
version="${BASH_REMATCH[1]}"
manifest="release/recovery-$version.json"
sha="$(jq -er '.source_sha | select(test("^[a-f0-9]{40}$"))' "$manifest")"
run="$(jq -er '.run_id | tostring | select(test("^[1-9][0-9]*$"))' "$manifest")"
code="$(jq -er '.version_code | tostring | select(test("^[1-9][0-9]*$"))' "$manifest")"
digest="$(jq -er '.apk_sha256 | select(test("^[a-f0-9]{64}$"))' "$manifest")"
[[ "$(git rev-list --parents -n1 "$head")" == "$head $sha" ]]
# Recovery changes infrastructure only. The APK remains byte-for-byte identical.
while IFS= read -r path; do
  case "$path" in
    .github/workflows/android.yml|scripts/publish-stable.sh|scripts/recover-release.sh|scripts/prepare-release.sh|"$manifest"|"release/notes-$version.md") ;;
    *) echo "::error::Unexpected recovery change: $path"; exit 1 ;;
  esac
done < <(git diff --name-only "$sha" "$head")
test -f "release/approved-$version.json"
meta="$(gh api "repos/$repo/actions/runs/$run")"
workflow="$(gh api "repos/$repo/actions/workflows/android.yml" --jq '.id')"
jq -e --arg sha "$sha" --arg repo "$repo" --arg branch "release-approved/$version" --argjson workflow "$workflow" '
  .head_sha==$sha and .head_repository.full_name==$repo and .head_branch==$branch and .workflow_id==$workflow and .status=="completed" and (.conclusion=="failure" or .conclusion=="success")
' <<< "$meta" >/dev/null
jobs="$(gh api "repos/$repo/actions/runs/$run/jobs?filter=latest&per_page=100")"
for job in "Allocate version and validate approval" "Unit tests and lint" "Android 30 instrumentation" "Android 35 instrumentation" "Build and verify permanently signed APK"; do
  jq -e --arg name "$job" 'any(.jobs[]; .name==$name and .conclusion=="success")' <<< "$jobs" >/dev/null
done
jq -e 'any(.jobs[]; .name=="Publish explicitly approved stable release" and (.conclusion=="failure" or .conclusion=="success"))' <<< "$jobs" >/dev/null
artifact="$(gh api "repos/$repo/actions/runs/$run/artifacts?per_page=100" | jq -cer --arg name "listamia-$version-signed-apk" '[.artifacts[]|select(.name==$name and .expired==false)] | if length==1 then .[0] else error("Verified artifact unavailable") end')"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
gh api "repos/$repo/actions/artifacts/$(jq -r '.id' <<< "$artifact")/zip" > "$tmp/release.zip"
[[ "sha256:$(sha256sum "$tmp/release.zip" | cut -d' ' -f1)" == "$(jq -r '.digest' <<< "$artifact")" ]]
mkdir -p dist
unzip -p "$tmp/release.zip" "Listamia-$version.apk" > "dist/Listamia-$version.apk"
[[ "$(sha256sum "dist/Listamia-$version.apk" | cut -d' ' -f1)" == "$digest" ]]
echo "Verified original signed artifact from run $run; no rebuild."
APPROVED_VERSION="$version" VERSION_CODE="$code" APK_SHA="$digest" RELEASE_TARGET_SHA="$sha" RECOVERY_VERIFIED="$sha" bash scripts/publish-stable.sh
