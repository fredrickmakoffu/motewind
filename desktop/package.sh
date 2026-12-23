#!/usr/bin/env bash
set -e
cd "$(dirname "$0")/.."
python3 tools/gen_murals.py >/dev/null && python3 desktop/build_web.py >/dev/null
rm -rf /tmp/motewind-desktop && mkdir -p /tmp/motewind-desktop/motewind-desktop/tools /tmp/motewind-desktop/motewind-desktop/app
cp -r desktop/web desktop/extension desktop/motewind-desktop desktop/install.sh desktop/uninstall.sh desktop/README.md desktop/EXTENSION_BRIEF.md desktop/build_web.py desktop/package.sh /tmp/motewind-desktop/motewind-desktop/
cp tools/gen_murals.py /tmp/motewind-desktop/motewind-desktop/tools/
cp -r app/assets /tmp/motewind-desktop/motewind-desktop/app/
tar -C /tmp/motewind-desktop -czf dist/motewind-desktop.tar.gz motewind-desktop
ls -l dist/motewind-desktop.tar.gz
