#!/usr/bin/env bash
set -euo pipefail
dir="$(cd "$(dirname "$0")" && pwd)"
# Extract the actual parser from the self-contained installer for tests.
eval "$(sed -n '/^verify_signer_report() {$/,/^}$/p' "$dir/install-build.sh")"
tmp="$(mktemp)"; trap 'rm -f "$tmp"' EXIT
pin="$(printf '%064d' 1)"
wrong="$(printf '%064d' 2)"
pass() { printf '%s\n' "$@" > "$tmp"; [[ "$(verify_signer_report "$tmp" "$pin")" = "$pin" ]]; }
reject() { printf '%s\n' "$@" > "$tmp"; if verify_signer_report "$tmp" "$pin" >/dev/null; then echo "Unexpected signer acceptance"; exit 1; fi; }
pass "Number of signers: 1" "Signer #1 certificate SHA-256 digest: $pin"
pass "V2 Signer: certificate SHA-256 digest: $pin"
pass "V3.0 Signer: certificate SHA-256 digest: $pin"
pass "Number of signers: 1" "V2 Signer: certificate SHA-256 digest: $pin" "V3.0 Signer: certificate SHA-256 digest: $pin"
reject "Number of signers: 1" "Signer #1 certificate SHA-256 digest: $wrong"
reject "V2 Signer: certificate SHA-256 digest: $pin" "V3.0 Signer: certificate SHA-256 digest: $wrong"
reject "Number of signers: 2" "Signer #1 certificate SHA-256 digest: $pin" "Signer #2 certificate SHA-256 digest: $pin"
reject "V2 Signer: certificate SHA-256 digest: $pin" "V2 Signer: certificate SHA-256 digest: $pin"
reject "V3.1 Signer: certificate SHA-256 digest: $pin"
reject "Source Stamp Signer certificate SHA-256 digest: $pin"
reject "Signer #1 certificate SHA-256 digest: $pin"
reject "Verifies"
echo "PASS: legacy and modern signer reports; mismatch, multiple signers, rotation and missing report rejected"
