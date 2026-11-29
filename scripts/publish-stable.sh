#!/usr/bin/env bash
set -euo pipefail
version="${APPROVED_VERSION:?Explicit approved version required}"
run="${VERIFIED_RUN_ID:?Successful verification run required}"
repo="${GITHUB_REPOSITORY:?}"
sha="${GITHUB_SHA:?}"
[[ "$repo" == RussoTurissto/listamia-android ]]
[[ "$version" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]]
[[ "$run" =~ ^[1-9][0-9]*$ ]]
[[ "$GITHUB_REF" == "refs/heads/development/$version" || "$GITHUB_REF" == refs/heads/main ]]
[[ "$(git rev-parse HEAD)" == "$sha" ]]
code="$(sed -nE 's/^[[:space:]]*versionCode = ([0-9]+)[[:space:]]*$/\1/p' app/build.gradle.kts)"
declared="$(sed -nE 's/^[[:space:]]*versionName = "([^"]+)"[[:space:]]*$/\1/p' app/build.gradle.kts)"
[[ "$declared" == "$version" && "$code" =~ ^[1-9][0-9]*$ ]]
notes="release/notes-$version.md"
test -s "$notes"
grep -Fx "<!-- Listamia-VersionCode: $code -->" "$notes"
# Same workflow, repository, exact head and completed success. Do not trust a fork or unrelated run.
meta="$(gh api "repos/$repo/actions/runs/$run")"
workflow="$(gh api "repos/$repo/actions/workflows/android.yml" --jq '.id')"
jq -e --arg sha "$sha" --arg repo "$repo" --argjson workflow "$workflow" '
  .head_sha==$sha and .head_repository.full_name==$repo and
  .workflow_id==$workflow and .status=="completed" and .conclusion=="success"
' <<< "$meta" >/dev/null
jobs="$(gh api "repos/$repo/actions/runs/$run/jobs?filter=latest&per_page=100")"
for name in "Unit tests and lint" "Android 30 instrumentation" "Android 35 instrumentation" "Build and verify permanently signed APK"; do
  jq -e --arg name "$name" 'any(.jobs[]; .name==$name and .conclusion=="success")' <<< "$jobs" >/dev/null
done
artifacts="$(gh api "repos/$repo/actions/runs/$run/artifacts?per_page=100")"
artifact="$(jq -cer --arg name "listamia-$version-signed-apk" '[.artifacts[] | select(.name==$name and .expired==false)] | if length==1 then .[0] else error("Missing unique signed artifact") end' <<< "$artifacts")"
id="$(jq -r '.id' <<< "$artifact")"
expected="$(jq -r '.digest' <<< "$artifact")"
[[ "$expected" =~ ^sha256:[a-f0-9]{64}$ ]]
dir="$(mktemp -d)"
trap 'rm -rf "$dir"' EXIT
gh api "repos/$repo/actions/artifacts/$id/zip" > "$dir/artifact.zip"
[[ "$(sha256sum "$dir/artifact.zip" | cut -d' ' -f1)" == "${expected#sha256:}" ]]
unzip -p "$dir/artifact.zip" "Listamia-$version.apk" > "$dir/Listamia.apk"
test -s "$dir/Listamia.apk"
apk="$dir/Listamia.apk"
signer="$(find "$ANDROID_HOME/build-tools" -mindepth 2 -maxdepth 2 -type f -name apksigner | sort -V | tail -1)"
test -x "$signer"
"$signer" verify --verbose --print-certs "$apk" > "$dir/signature"
grep -Eq '^Number of signers:[[:space:]]*1[[:space:]]*$' "$dir/signature"
digests="$(sed -nE 's/^[[:space:]]*(Signer #[0-9]+ |V[0-9]+ Signer: )certificate SHA-256 digest:[[:space:]]*([[:xdigit:]]{64})[[:space:]]*$/\2/p' "$dir/signature" | tr '[:upper:]' '[:lower:]' | sort -u)"
[[ "$digests" == 128732d4498d2f8bbd6c0595c3b13058f0f3ed874e002fa9d29b514dd2381961 ]]
aapt="$(dirname "$signer")/aapt"
test -x "$aapt"
badging="$("$aapt" dump badging "$apk" | sed -n '1p')"
[[ "$badging" == "package: name='com.listamia.app' versionCode='$code' versionName='$version'"* ]]
digest="$(sha256sum "$apk" | cut -d' ' -f1)"
size="$(stat -c '%s' "$apk")"
tag="v$version"
# Never overwrite an existing release or tag.
if gh release view "$tag" --repo "$repo" >/dev/null 2>&1; then
  echo "::error::Release already exists"; exit 1
fi
if git ls-remote --exit-code --tags origin "refs/tags/$tag" >/dev/null 2>&1; then
  echo "::error::Tag already exists"; exit 1
fi
# Create as draft, verify public-updater metadata before exposing it.
gh release create "$tag" "$apk" --repo "$repo" --target "$sha" --draft --title "Листамия $version" --notes-file "$notes"
release="$(gh release view "$tag" --repo "$repo" --json databaseId,isDraft,isPrerelease,tagName,body)"
jq -e --arg tag "$tag" --arg marker "<!-- Listamia-VersionCode: $code -->" '.isDraft and (.isPrerelease|not) and .tagName==$tag and (.body|contains($marker))' <<< "$release" >/dev/null
rid="$(jq -r '.databaseId' <<< "$release")"
# Read the REST asset digest, the same field the installed app requires.
assets="$(gh api "repos/$repo/releases/$rid/assets")"
jq -e --arg url "https://github.com/$repo/releases/download/$tag/Listamia.apk" --arg digest "sha256:$digest" --argjson size "$size" '
  length==1 and .[0].name=="Listamia.apk" and .[0].state=="uploaded" and
  .[0].browser_download_url==$url and .[0].digest==$digest and .[0].size==$size
' <<< "$assets" >/dev/null
gh release edit "$tag" --repo "$repo" --draft=false --prerelease=false --latest
# Verify the exact public latest feed used by version 0.7.2.
for attempt in 1 2 3 4 5; do
  if gh api "repos/$repo/releases/latest" | jq -e --arg tag "$tag" --arg digest "sha256:$digest" --arg marker "<!-- Listamia-VersionCode: $code -->" '
     .tag_name==$tag and (.draft|not) and (.prerelease|not) and (.body|contains($marker)) and
     any(.assets[]; .name=="Listamia.apk" and .digest==$digest)
  ' >/dev/null; then
    echo "Verified latest release: https://github.com/$repo/releases/tag/$tag"
    exit 0
  fi
  sleep 3
done
echo "::error::Published release but latest feed did not verify; inspect release before any retry."
exit 1
