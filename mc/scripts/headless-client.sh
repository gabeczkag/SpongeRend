#!/usr/bin/env bash
# Runs a 26.2 (or another node) client benchmark on a private Xvfb display:
# no window on your desktop, but the game still renders real frames.
#
# Usage:
#   scripts/headless-client.sh [version] [bench-label]
#
# Env:
#   HEADLESS_SECONDS=240     hard timeout
#   HEADLESS_DISTANCE=4      benchmark render distance
#   HEADLESS_SHOTS=1         capture Xvfb screenshots every 10 s (0 = off)
#   HEADLESS_GAME_SHOTS=1    capture an in-game PNG after full load
#   HEADLESS_UI=1            open the settings + resource screens and capture them
#   HEADLESS_PREGEN=256      run /spongerend pregen <blocks> after joining a test world
#   HEADLESS_PREFETCH_TEST=1 add one prefetch ticket in the test world
#   XVFB_BIN=/path/to/Xvfb   override the Xvfb binary
#
# First run: scripts/install-xvfb-local.sh (no root needed on Ubuntu).
set -euo pipefail
cd "$(dirname "$0")/.."

VERSION="${1:-26.2}"
LABEL="${2:-headless}"
SECONDS_LIMIT="${HEADLESS_SECONDS:-240}"
BENCH_DISTANCE="${HEADLESS_DISTANCE:-4}"
SHOTS="${HEADLESS_SHOTS:-1}"
GAME_SHOTS="${HEADLESS_GAME_SHOTS:-0}"
UI_PREVIEW="${HEADLESS_UI:-0}"
PREGEN="${HEADLESS_PREGEN:-}"
PREFETCH_TEST="${HEADLESS_PREFETCH_TEST:-}"

if [ "$VERSION" = "--help" ] || [ "$VERSION" = "-h" ]; then
    sed -n '2,20p' "$0"
    exit 0
fi

XVFB="${XVFB_BIN:-}"
if [ -z "$XVFB" ]; then
    if command -v Xvfb >/dev/null 2>&1; then
        XVFB="$(command -v Xvfb)"
    elif [ -x "scripts/.tools/xvfb/usr/bin/Xvfb" ]; then
        XVFB="$PWD/scripts/.tools/xvfb/usr/bin/Xvfb"
    else
        echo "Xvfb not found. Run: scripts/install-xvfb-local.sh" >&2
        exit 1
    fi
fi

# Pick a free display number.
DISPLAY_NUM=99
while [ -e "/tmp/.X11-unix/X$DISPLAY_NUM" ]; do
    DISPLAY_NUM=$((DISPLAY_NUM - 1))
done

OUT="versions/$VERSION/run/headless/$LABEL-$(date +%Y%m%d-%H%M%S)"
mkdir -p "$OUT"

XPID=""
SHOTPID=""
cleanup() {
    if [ -n "$SHOTPID" ]; then kill "$SHOTPID" 2>/dev/null || true; fi
    if [ -n "$XPID" ]; then kill "$XPID" 2>/dev/null || true; fi
    pkill -f "spongerend.benchmark=$LABEL" 2>/dev/null || true
}
trap cleanup EXIT INT TERM

"$XVFB" ":$DISPLAY_NUM" -screen 0 1280x720x24 -ac -nolisten tcp >"$OUT/xvfb.log" 2>&1 &
XPID=$!
for _ in $(seq 1 50); do
    [ -e "/tmp/.X11-unix/X$DISPLAY_NUM" ] && break
    sleep 0.2
done
if [ ! -e "/tmp/.X11-unix/X$DISPLAY_NUM" ]; then
    echo "Xvfb failed to start; see $OUT/xvfb.log" >&2
    exit 1
fi

export DISPLAY=":$DISPLAY_NUM"
export LIBGL_ALWAYS_SOFTWARE=1

if [ "$SHOTS" = "1" ]; then
    (
        i=0
        while :; do
            sleep 10
            i=$((i + 1))
            xwd -root -silent -out "$OUT/shot-$i.xwd" 2>/dev/null || exit 0
        done
    ) &
    SHOTPID=$!
fi

if [ -n "${SPONGEREND_JAVA_HOME:-}" ]; then
    export JAVA_HOME="$SPONGEREND_JAVA_HOME"
elif [ -d "$HOME/.local/jdk25" ]; then
    export JAVA_HOME="$HOME/.local/jdk25"
fi

echo "headless: $VERSION / $LABEL on :$DISPLAY_NUM (log: $OUT/run.log)"
SHOT_ARG=()
if [ "$GAME_SHOTS" = "1" ]; then
    SHOT_ARG=(-PbenchShots=true)
fi
if [ "$UI_PREVIEW" = "1" ]; then
    SHOT_ARG+=(-PbenchUi=true)
fi
if [ -n "$PREGEN" ]; then
    SHOT_ARG+=(-PpregenTest="$PREGEN")
fi
if [ -n "$PREFETCH_TEST" ]; then
    SHOT_ARG+=(-PprefetchTest="$PREFETCH_TEST")
fi

set +e
timeout "$SECONDS_LIMIT" ./gradlew ":$VERSION:runClient" \
    -Pbench="$LABEL" -PbenchDistance="$BENCH_DISTANCE" "${SHOT_ARG[@]}" \
    --console=plain 2>&1 | tee "$OUT/run.log"
STATUS=${PIPESTATUS[0]}
set -e

if command -v python3 >/dev/null 2>&1 && python3 -c 'import PIL' >/dev/null 2>&1; then
    for f in "$OUT"/shot-*.xwd; do
        [ -e "$f" ] || continue
        python3 scripts/xwd2png.py "$f" "${f%.xwd}.png" >/dev/null 2>&1 || true
    done
fi

echo
echo "status=$STATUS screenshots=$OUT"
grep -E "SpongeMotion|benchmark\\[.*\\]: done|Failed to load post chain|does not use sampler|Crash Report|Mixin apply|InvalidInjection" "$OUT/run.log" | tail -12 || true
exit "$STATUS"
