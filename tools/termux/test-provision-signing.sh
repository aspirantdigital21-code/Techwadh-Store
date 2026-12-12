#!/usr/bin/env bash
# Real keytool, fake GitHub, isolated home; no production signing keys or network.
set -euo pipefail
umask 077
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
export HOME="$work/home" MOCK_STATE="$work/state"
mkdir -p "$HOME" "$MOCK_STATE" "$work/bin"
export PATH="$work/bin:$PATH"
cat > "$work/bin/gh" <<'MOCK'
#!/usr/bin/env bash
set -euo pipefail
case "$1 $2" in
  "auth status") exit 0 ;;
  "api --method")
    for arg in "$@"; do
      if [[ "$arg" = content=* ]]; then printf '%s' "$arg" | cut -d= -f2- | base64 -d > "$MOCK_STATE/pin"; fi
    done
    echo mock-commit ;;
  "secret list")
    for f in "$MOCK_STATE"/TECHWADH_*; do [[ ! -f "$f" ]] || basename "$f"; done; exit 0 ;;
  "secret set")
    sha256sum | cut -d' ' -f1 > "$MOCK_STATE/$3" ;;
  *)
    if [[ "$2" = */git/trees/main* ]]; then
      if [[ -f "$MOCK_STATE/pin" ]]; then echo '{"truncated":false,"tree":[{"path":"signing/certificate.sha256"}]}'; else echo '{"truncated":false,"tree":[]}'; fi
    elif [[ "$2" = */contents/signing/certificate.sha256* ]]; then base64 -w0 "$MOCK_STATE/pin"
    else exit 2; fi ;;
esac
MOCK
chmod 700 "$work/bin/gh"
script="$(cd "$(dirname "$0")" && pwd)/provision-signing.sh"
bash -n "$script"
# First run creates identity, declines backup, and must not send secrets.
if bash "$script" <<< NO > "$work/decline.log" 2>&1; then echo "Unexpected success without backup"; exit 1; fi
dir="$HOME/.techwadh-signing"
test -f "$dir/techwadh-release.p12"
test -f "$dir/signing-password"
test -f "$dir/certificate.sha256"
test ! -f "$MOCK_STATE/pin"
keyhash="$(sha256sum "$dir/techwadh-release.p12")"
passhash="$(sha256sum "$dir/signing-password")"
[[ "$(cat "$dir/signing-password")" =~ ^[a-f0-9]{64}$ ]]
bash "$script" <<< BACKED-UP > "$work/provision.log" 2>&1
cmp "$dir/certificate.sha256" "$MOCK_STATE/pin"
for name in KEYSTORE_B64 STORE_PASSWORD KEY_ALIAS KEY_PASSWORD; do test -s "$MOCK_STATE/TECHWADH_$name"; done
cmp "$MOCK_STATE/TECHWADH_STORE_PASSWORD" "$MOCK_STATE/TECHWADH_KEY_PASSWORD"
bash "$script" </dev/null > "$work/retry.log" 2>&1
test "$keyhash" = "$(sha256sum "$dir/techwadh-release.p12")"
test "$passhash" = "$(sha256sum "$dir/signing-password")"
# Logs must never include generated password.
if grep -Fq -f "$dir/signing-password" "$work/"*.log; then echo "Password leaked in log"; exit 1; fi
# Remote pin mismatch must stop without changing local identity.
printf '%064d\n' 0 > "$MOCK_STATE/pin"
if bash "$script" </dev/null > "$work/mismatch.log" 2>&1; then echo "Accepted wrong pin"; exit 1; fi
cmp "$dir/certificate.sha256" <(printf '%s\n' "$(keytool -exportcert -alias techwadh -keystore "$dir/techwadh-release.p12" -storepass:file "$dir/signing-password" | sha256sum | cut -d' ' -f1)")
mv "$dir/techwadh-release.p12" "$work/original.p12"
if bash "$script" </dev/null > "$work/missing.log" 2>&1; then echo "Regenerated missing key"; exit 1; fi
test ! -f "$dir/techwadh-release.p12"
echo "PASS: automatic password, backup gate, retry identity, pin mismatch and missing-key protection"
