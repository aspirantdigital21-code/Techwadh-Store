#!/usr/bin/env bash
set -euo pipefail
# ubuntu-24.04 runners normally have these packages already. Do not contact
# unrelated preconfigured third-party repositories just to run the Mesa test.
missing=0
for p in libegl1 libgles2 libgl1-mesa-dri; do
  if ! dpkg-query -W -f='${Status}' "$p" 2>/dev/null | grep -qx 'install ok installed'; then missing=1; fi
done
if [[ "$missing" == 1 ]]; then
  source=/etc/apt/sources.list.d/ubuntu.sources
  test -r "$source"
  apt_options=(-o "Dir::Etc::sourcelist=$source" -o "Dir::Etc::sourceparts=-" -o "Acquire::Retries=3")
  sudo apt-get "${apt_options[@]}" update -qq
  sudo apt-get "${apt_options[@]}" install -y libegl1 libgles2 libgl1-mesa-dri
fi
python3 tools/ci/test-railway-gles.py
