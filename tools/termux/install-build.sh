#!/usr/bin/env bash
# Arguments: exact build number, successful workflow run ID, full source commit SHA.
set -euo pipefail
repo=aspirantdigital21-code/Techwadh-Store
build="$1"; run="$2"; commit="$3"
[[ "$build" =~ ^[1-9][0-9]{0,8}$ && "$run" =~ ^[0-9]+$ && "$commit" =~ ^[a-f0-9]{40}$ ]]
for cmd in gh jq sha256sum apksigner aapt termux-open; do command -v "$cmd" >/dev/null || { echo "Missing $cmd; stop."; exit 1; }; done
pin="$(cat "$HOME/.techwadh-signing/certificate.sha256")"
[[ "$pin" =~ ^[a-f0-9]{64}$ ]]
status="$(gh api "repos/$repo/actions/runs/$run")"
jq -e --arg sha "$commit" '.head_sha==$sha and .head_branch=="main" and (.event=="workflow_dispatch" or .event=="push") and .path==".github/workflows/signed-release.yml" and .status=="completed" and .conclusion=="success"' <<< "$status" >/dev/null || { echo "Build-$build CI not successful for exact commit/run; stop."; exit 1; }
tag="build-$build"; apk="TechWadh-Store-Build-$build.apk"
release="$(gh api "repos/$repo/releases/tags/$tag")"
jq -e --arg tag "$tag" '.tag_name==$tag and .draft==false' <<< "$release" >/dev/null
ref="$(gh api "repos/$repo/git/ref/tags/$tag")"
type="$(jq -r .object.type <<< "$ref")"; sha="$(jq -r .object.sha <<< "$ref")"
if [[ "$type" = tag ]]; then ref="$(gh api "repos/$repo/git/tags/$sha")"; type="$(jq -r .object.type <<< "$ref")"; sha="$(jq -r .object.sha <<< "$ref")"; fi
[[ "$type" = commit && "$sha" = "$commit" ]] || { echo "Tag/commit mismatch"; exit 1; }
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
gh release download "$tag" --repo "$repo" --dir "$tmp" --pattern "$apk" --pattern SHA256SUMS --pattern signing.txt --pattern build-info.txt
for item in "$apk" SHA256SUMS signing.txt build-info.txt; do test -f "$tmp/$item"; done
for value in "build=$build" "commit=$commit" "run_id=$run" "application_id=com.techwadh.store" "version_code=$build" "signer_sha256=$pin"; do grep -Fxq "$value" "$tmp/build-info.txt" || { echo "Metadata mismatch: $value"; exit 1; }; done
expected="$(cut -d' ' -f1 "$tmp/SHA256SUMS")"
[[ "$expected" =~ ^[a-f0-9]{64}$ ]]
actual="$(sha256sum "$tmp/$apk" | cut -d' ' -f1)"
[[ "$actual" = "$expected" ]] || { echo "APK SHA-256 mismatch"; exit 1; }
echo "APK checksum verified: $actual"
echo "Local apksigner version: $(apksigner version)"
if ! LC_ALL=C apksigner verify --verbose --print-certs "$tmp/$apk" > "$tmp/local-signature.txt" 2>&1; then
  cat "$tmp/local-signature.txt"
  echo "APK cryptographic verification failed; stop."
  exit 1
fi
# SDK 35 reports Signer #1; SDK 37 can report one certificate per scheme.
# Reject unknown signer labels, duplicate signers, rotation and any differing digest.
verify_signer_report() {
  local report="$1" expected_pin="$2"
  LC_ALL=C awk -v pin="$expected_pin" '
    BEGIN { valid=0; old=0; modern=0; countLines=0; bad=0 }
    { sub(/\r$/, "") }
    /^Number of signers:/ {
      countLines++
      if ($0 !~ /^Number of signers:[[:space:]]*1[[:space:]]*$/) bad=1
    }
    /certificate SHA-256 digest:/ {
      label=$0
      sub(/[[:space:]]*certificate SHA-256 digest:.*/, "", label)
      digest=$0
      sub(/^.*certificate SHA-256 digest:[[:space:]]*/, "", digest)
      sub(/[[:space:]]+$/, "", digest)
      digest=tolower(digest)
      if (length(digest)!=64 || digest !~ /^[0-9a-f]+$/ || digest!=pin) bad=1
      if (label=="Signer #1") old++
      else if (label ~ /^V(1|2|3(\.0)?|4) Signer:$/) {
        modern++
        if (seen[label]++) bad=1
      } else bad=1
      valid++
    }
    END {
      if (bad || countLines>1 || valid<1 || (old && modern) || old>1 ||
          (old==1 && countLines!=1) || (!old && !modern)) exit 1
      print pin
    }
  ' "$report"
}
if ! cert="$(verify_signer_report "$tmp/local-signature.txt" "$pin")"; then
  echo "APK signer report rejected. Expected permanent certificate: $pin"
  cat "$tmp/local-signature.txt"
  echo "Signer mismatch or unsupported verifier output; installation stopped."
  exit 1
fi
echo "APK signature and permanent signer verified: $cert"
aapt dump badging "$tmp/$apk" > "$tmp/local-badging.txt"
grep -Fq "package: name='com.techwadh.store' versionCode='$build'" "$tmp/local-badging.txt" || { echo "Package/version mismatch"; exit 1; }
base="/storage/emulated/0/Download/TechWadh Store/apk"
mkdir -p "$base"
dest="$base/Build-$build"
mkdir "$dest" || { echo "Build folder exists; not overwriting."; exit 1; }
cp "$tmp/"* "$dest/"
[[ "$(sha256sum "$dest/$apk" | cut -d' ' -f1)" = "$expected" ]] || { echo "Saved APK checksum mismatch"; exit 1; }
echo "Build-$build verified: CI, SHA-256, APK signature, signer, package and version."
echo "APK saved: $dest/$apk"
termux-open --view --content-type application/vnd.android.package-archive "$dest/$apk"
echo "Android installer requested; confirm installation on device."
