#!/usr/bin/env bash
# One-time setup in private Termux storage. Never print or commit credentials.
set +x
set -euo pipefail
umask 077
repo=aspirantdigital21-code/Techwadh-Store
home="$HOME/.techwadh-signing"
mkdir -p "$home"
chmod 700 "$home"
key="$home/techwadh-release.p12"
password="$home/signing-password"
pin="$home/certificate.sha256"
alias=techwadh
for cmd in gh keytool sha256sum base64 jq od tr flock; do
  command -v "$cmd" >/dev/null || { echo "Missing $cmd"; exit 1; }
done
exec 9>"$home/.provision.lock"
flock -n 9 || { echo "Another signing setup is running; stop."; exit 1; }
gh auth status --hostname github.com
tree="$(gh api "repos/$repo/git/trees/main?recursive=1")"
[[ "$(jq -r .truncated <<< "$tree")" = false ]]
remote_pin=""
if jq -e '.tree[] | select(.path=="signing/certificate.sha256")' <<< "$tree" >/dev/null; then
  remote_pin="$(gh api "repos/$repo/contents/signing/certificate.sha256?ref=main" --jq .content | base64 -d)"
  [[ "$remote_pin" =~ ^[a-f0-9]{64}$ ]]
fi
secrets="$(gh secret list --repo "$repo" --json name --jq '.[].name')"
if [[ ! -f "$key" ]] && { [[ -n "$remote_pin" ]] || grep -q '^TECHWADH_' <<< "$secrets" || [[ -f "$pin" ]]; }; then
  echo "STOP: existing signing identity but local key absent. Restore the original backup."
  exit 1
fi
if [[ -f "$key" && ! -f "$password" ]]; then
  echo "STOP: existing key without its password file. Restore the original credentials; never regenerate."
  exit 1
fi
temp=""
trap 'unset TECHWADH_PASSWORD; if [[ -n "$temp" ]]; then rm -rf -- "$temp"; fi' EXIT
if [[ ! -f "$password" ]]; then
  temp="$(mktemp -d "$home/.setup.XXXXXXXX")"
  od -An -v -tx1 -N32 /dev/urandom | tr -d ' \n' > "$temp/password"
  printf '\n' >> "$temp/password"
  [[ "$(cat "$temp/password")" =~ ^[a-f0-9]{64}$ ]]
  mv -- "$temp/password" "$password"
  rmdir "$temp"; temp=""
fi
chmod 600 "$password"
TECHWADH_PASSWORD="$(cat "$password")"
[[ "$TECHWADH_PASSWORD" =~ ^[a-f0-9]{64}$ ]] || { echo "STOP: invalid automatic password file; restore original credentials."; exit 1; }
export TECHWADH_PASSWORD
if [[ ! -f "$key" ]]; then
  temp="$(mktemp -d "$home/.setup.XXXXXXXX")"
  keytool -genkeypair -alias "$alias" -keyalg RSA -keysize 3072 -validity 36500 -dname "CN=TechWadh Store Release" -storetype PKCS12 -keystore "$temp/key.p12" -storepass:env TECHWADH_PASSWORD -keypass:env TECHWADH_PASSWORD
  mv -- "$temp/key.p12" "$key"
  rmdir "$temp"; temp=""
fi
chmod 600 "$key"
actual="$(keytool -exportcert -alias "$alias" -keystore "$key" -storetype PKCS12 -storepass:env TECHWADH_PASSWORD | sha256sum | cut -d' ' -f1)"
[[ "$actual" =~ ^[a-f0-9]{64}$ ]]
if [[ -f "$pin" ]]; then [[ "$(cat "$pin")" = "$actual" ]] || { echo "STOP: local certificate mismatch"; exit 1; }; fi
if [[ -n "$remote_pin" ]]; then [[ "$remote_pin" = "$actual" ]] || { echo "STOP: repository certificate mismatch"; exit 1; }; fi
printf '%s\n' "$actual" > "$pin"
chmod 600 "$pin"
echo "Permanent signing identity ready. Password generated and managed automatically."
echo "Private files to back up securely (never upload to Git or send in chat):"
printf '  %s\n' "$key" "$password" "$pin"
echo "Use a trusted encrypted backup/vault outside Termux; do not copy these together into unencrypted shared storage."
echo "Termux uninstall can erase these files. No signing password entry is required."
if [[ ! -f "$home/.backup-confirmed" ]] || [[ "$(cat "$home/.backup-confirmed")" != "$actual" ]]; then
  read -rp "Type BACKED-UP after making a separate secure backup: " acknowledged
  [[ "$acknowledged" = BACKED-UP ]] || { echo "Stopped safely; rerun to reuse the same key and password."; exit 1; }
  printf '%s\n' "$actual" > "$home/.backup-confirmed"
fi
if [[ -z "$remote_pin" ]]; then
  gh api --method PUT "repos/$repo/contents/signing/certificate.sha256" -f message="security: pin permanent public APK signer" -f branch=main -f content="$(base64 -w0 "$pin")" --jq .commit.sha
fi
base64 -w0 "$key" | gh secret set TECHWADH_KEYSTORE_B64 --repo "$repo"
printf '%s' "$TECHWADH_PASSWORD" | gh secret set TECHWADH_STORE_PASSWORD --repo "$repo"
printf '%s' "$alias" | gh secret set TECHWADH_KEY_ALIAS --repo "$repo"
printf '%s' "$TECHWADH_PASSWORD" | gh secret set TECHWADH_KEY_PASSWORD --repo "$repo"
unset TECHWADH_PASSWORD
echo "Signing secrets provisioned. Public certificate SHA-256: $actual"
echo "No APK released yet. Do not share keystore/password."
