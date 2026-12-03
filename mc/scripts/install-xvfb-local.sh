#!/usr/bin/env bash
# Installs a private Xvfb under scripts/.tools without root.
# Used by headless-client.sh so the game can render off-screen.
set -euo pipefail
cd "$(dirname "$0")"
TOOLS=".tools"
PREFIX="$TOOLS/xvfb"

if [ -x "$PREFIX/usr/bin/Xvfb" ]; then
    echo "Xvfb already present: $PREFIX/usr/bin/Xvfb"
    exit 0
fi

if ! command -v apt-get >/dev/null 2>&1 || ! command -v dpkg-deb >/dev/null 2>&1; then
    echo "Need apt-get and dpkg-deb (Ubuntu/Debian), or install Xvfb yourself." >&2
    exit 1
fi

mkdir -p "$TOOLS"
cd "$TOOLS"
rm -f xvfb_*.deb
apt-get download xvfb
DEB=$(ls -1 xvfb_*.deb | head -1)
dpkg-deb -x "$DEB" xvfb
rm -f "$DEB"

if [ ! -x "$PREFIX/usr/bin/Xvfb" ]; then
    echo "Xvfb extraction failed" >&2
    exit 1
fi
echo "Installed: $PREFIX/usr/bin/Xvfb"
