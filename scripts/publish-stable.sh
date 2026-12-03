#!/usr/bin/env bash
set -euo pipefail
version="${APPROVED_VERSION:?}"
code="${VERSION_CODE:?}"
repo="${GITHUB_REPOSITORY:?}"
sha="${SOURCE_SHA:?}"
target_sha="${RELEASE_TARGET_SHA:-$sha}"
[[ "$repo" == RussoTurissto/listamia-android ]]
[[ "$target_sha" =~ ^[a-f0-9]{40}$ ]]
if [[ "$GITHUB_HEAD_REF" == "release-approved/$version" ]]; then
  [[ "$target_sha" == "$sha" ]]
else
  [[ "$GITHUB_HEAD_REF" == "release-recovery/$version" && "${RECOVERY_VERIFIED:-}" == "$target_sha" ]]
fi
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ && "$code" =~ ^[1-9][0-9]*$ ]]
[[ "$(git rev-parse HEAD)" == "$sha" ]]
test -f "release/approved-$version.json"
dir="$(mktemp -d)"
trap 'rm -rf "$dir"' EXIT
apk="$dir/Listamia.apk"
cp "dist/Listamia-$version.apk" "$apk"
[[ "$(sha256sum "$apk" | cut -d' ' -f1)" == "${APK_SHA:?}" ]]
notes="$dir/notes.md"
if [[ ! -s "release/notes-$version.md" ]]; then
  echo "::error::Missing release notes: release/notes-$version.md"; exit 1
fi
sed '/<!-- Listamia-VersionCode: [0-9]* -->/d' "release/notes-$version.md" > "$notes"
printf '\n<!-- Listamia-VersionCode: %s -->\n' "$code" >> "$notes"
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
marker="<!-- Listamia-VersionCode: $code -->"
url="https://github.com/$repo/releases/download/$tag/Listamia.apk"
# Draft releases have temporary download URLs. Resolve by release ID, not URL/tag.
find_release() {
  # A missing release is a valid null result; jq -e would abort the caller under set -e.
  gh api --paginate "repos/$repo/releases?per_page=100" | jq -sc --arg tag "$tag" '
    [.[][] | select(.tag_name==$tag)] | if length>1 then error("Duplicate releases") else .[0] // null end'
}
release="$(find_release)"
if [[ "$release" == null ]]; then
  if gh api "repos/$repo/git/ref/tags/$tag" >/dev/null 2>&1; then
    echo "::error::Tag already exists without matching release"; exit 1
  fi
  gh release create "$tag" "$apk" --repo "$repo" --target "$target_sha" --draft --title "Листамия $version" --notes-file "$notes"
  release="$(find_release)"
fi
# Never overwrite unrelated or mismatched releases/assets.
jq -e --arg tag "$tag" --arg sha "$target_sha" --arg marker "$marker" '
  .tag_name==$tag and .target_commitish==$sha and (.prerelease|not) and (.body|contains($marker))
' <<< "$release" >/dev/null
rid="$(jq -er '.id | numbers' <<< "$release")"
assets="$(gh api "repos/$repo/releases/$rid/assets?per_page=100")"
jq -e --arg digest "sha256:$digest" --argjson size "$size" '
  length==1 and .[0].name=="Listamia.apk" and .[0].state=="uploaded" and
  .[0].digest==$digest and .[0].size==$size
' <<< "$assets" >/dev/null
if [[ "$(jq -r '.draft' <<< "$release")" == true ]]; then
  if tag_ref="$(gh api "repos/$repo/git/ref/tags/$tag" 2>/dev/null)"; then
    jq -e --arg sha "$target_sha" '.object.type=="commit" and .object.sha==$sha' <<< "$tag_ref" >/dev/null
  fi
  # PATCH by immutable numeric ID works for both tagged and untagged drafts.
  gh api --method PATCH "repos/$repo/releases/$rid" -F draft=false -F prerelease=false -f make_latest=true >/dev/null
fi
# Check the actual public feed, including the final URL, digest, size and source tag.
for attempt in 1 2 3 4 5; do
  if gh api "repos/$repo/releases/latest" | jq -e --arg tag "$tag" --arg sha "$target_sha" --arg url "$url" --arg digest "sha256:$digest" --arg marker "$marker" --argjson size "$size" --argjson rid "$rid" '
      .id==$rid and .tag_name==$tag and .target_commitish==$sha and (.draft|not) and (.prerelease|not) and (.body|contains($marker)) and
      (.assets|length==1) and any(.assets[]; .name=="Listamia.apk" and .state=="uploaded" and .browser_download_url==$url and .digest==$digest and .size==$size)
    ' >/dev/null && gh api "repos/$repo/git/ref/tags/$tag" | jq -e --arg sha "$target_sha" '.object.type=="commit" and .object.sha==$sha' >/dev/null; then
    echo "Verified latest release: https://github.com/$repo/releases/tag/$tag"
    exit 0
  fi
  sleep 3
done
echo "::error::Public latest feed did not verify; inspect release before retry."
exit 1
