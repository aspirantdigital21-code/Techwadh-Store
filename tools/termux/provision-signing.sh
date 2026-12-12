#!/usr/bin/env bash
# Run only on the user's own Termux. No secrets printed or committed.
set -euo pipefail
umask 077
repo=aspirantdigital21-code/Techwadh-Store
home="$HOME/.techwadh-signing"
mkdir -p "$home"
chmod 700 "$home"
key="$home/techwadh-release.p12"
pin="$home/certificate.sha256"
alias=techwadh
for cmd in gh keytool sha256sum base64 jq; do command -v "$cmd" >/dev/null || { echo "Missing $cmd"; exit 1; }; done
gh auth status --hostname github.com
tree="$(gh api "repos/$repo/git/trees/main?recursive=1")"
[[ "$(jq -r .truncated <<< "$tree")" = false ]]
remote_pin=""
if jq -e '.tree[] | select(.path=="signing/certificate.sha256")' <<< "$tree" >/dev/null; then
  remote_pin="$(gh api "repos/$repo/contents/signing/certificate.sha256?ref=main" --jq .content | base64 -d)"
  [[ "$remote_pin" =~ ^[a-f0-9]{64}$ ]]
fi
secrets="$(gh secret list --repo "$repo" --json name --jq '.[].name')"
if [[ ! -f "$key" ]] && { [[ -n "$remote_pin" ]] || grep -q '^TECHWADH_' <<< "$secrets"; }; then
  echo "STOP: existing remote signing identity/secrets but local key absent. Restore original backup; never regenerate."
  exit 1
fi
if [[ -f "$pin" && ! -f "$key" ]]; then echo "STOP: local certificate exists without key. Restore backup."; exit 1; fi
read -rsp "Enter strong keystore password (remember it securely): " TECHWADH_PASSWORD; echo
export TECHWADH_PASSWORD
trap 'unset TECHWADH_PASSWORD confirm' EXIT
[[ "$TECHWADH_PASSWORD" =~ ^[[:print:]]{16,}$ ]] || { echo "Use at least 16 printable characters."; exit 1; }
if [[ ! -f "$key" ]]; then
  read -rsp "Confirm password: " confirm; echo
  [[ "$confirm" = "$TECHWADH_PASSWORD" ]] || { echo "Password mismatch"; exit 1; }
  unset confirm
  keytool -genkeypair -alias "$alias" -keyalg RSA -keysize 3072 -validity 36500 -dname "CN=TechWadh Store Release" -storetype PKCS12 -keystore "$key" -storepass:env TECHWADH_PASSWORD -keypass:env TECHWADH_PASSWORD
fi
actual="$(keytool -exportcert -alias "$alias" -keystore "$key" -storetype PKCS12 -storepass:env TECHWADH_PASSWORD | sha256sum | cut -d' ' -f1)"
[[ "$actual" =~ ^[a-f0-9]{64}$ ]]
if [[ -f "$pin" ]]; then [[ "$(cat "$pin")" = "$actual" ]] || { echo "STOP: local certificate mismatch"; exit 1; }; fi
if [[ -n "$remote_pin" ]]; then [[ "$remote_pin" = "$actual" ]] || { echo "STOP: repository certificate mismatch"; exit 1; }; fi
printf '%s\n' "$actual" > "$pin"
echo "Encrypted PKCS12 key saved in private Termux storage: $key"
echo "Before continuing, copy this encrypted key to separate secure storage and keep the password in a password manager. Uninstalling Termux can erase this local copy."
read -rp "Type BACKED-UP after securing a separate backup: " acknowledged
[[ "$acknowledged" = BACKED-UP ]] || { echo "Stopped safely; rerun with the same key and password."; exit 1; }
if [[ -z "$remote_pin" ]]; then
  gh api --method PUT "repos/$repo/contents/signing/certificate.sha256" -f message="security: pin permanent public APK signer" -f branch=main -f content="$(base64 -w0 "$pin")" --jq .commit.sha
fi
base64 -w0 "$key" | gh secret set TECHWADH_KEYSTORE_B64 --repo "$repo"
printf '%s' "$TECHWADH_PASSWORD" | gh secret set TECHWADH_STORE_PASSWORD --repo "$repo"
printf '%s' "$alias" | gh secret set TECHWADH_KEY_ALIAS --repo "$repo"
printf '%s' "$TECHWADH_PASSWORD" | gh secret set TECHWADH_KEY_PASSWORD --repo "$repo"
echo "Signing secrets provisioned. Public certificate SHA-256: $actual"
echo "No APK released yet. Do not share keystore/password."
