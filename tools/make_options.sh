#!/usr/bin/env bash
# Renders the three touch directions with the app shaders and builds a 3-up preview.
# Needs: Python 3.10+ with moderngl, numpy, pillow; ffmpeg; EGL/OpenGL; DejaVu font.
set -euo pipefail
cd "$(dirname "$0")/.."
PY="${PYTHON:-python3}"
OUT="${OUT:-dist}"
TMP="${TMPDIR:-/tmp}/motewind-options"
FONT="${FONT:-/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf}"
[ -f "$FONT" ] || FONT="/usr/share/fonts/dejavu-sans-fonts/DejaVuSans-Bold.ttf"
mkdir -p "$OUT" "$TMP"
for pair in "0 silk" "1 ink" "2 stardust"; do
  set -- $pair
  "$PY" tools/preview.py video "$1" "$TMP/$2.mp4" --overlay --width 540 --height 1200
done
ffmpeg -y -loglevel error -i "$TMP/silk.mp4" -i "$TMP/ink.mp4" -i "$TMP/stardust.mp4" \
  -filter_complex "[0:v]drawtext=fontfile=$FONT:text='A  ·  SILK  —  soft ripple':fontcolor=white:fontsize=25:x=(w-text_w)/2:y=34[a];[1:v]drawtext=fontfile=$FONT:text='B  ·  INK  —  curling wake  ★':fontcolor=white:fontsize=25:x=(w-text_w)/2:y=34[b];[2:v]drawtext=fontfile=$FONT:text='C  ·  STARDUST  —  shimmer':fontcolor=white:fontsize=25:x=(w-text_w)/2:y=34[c];[a][b][c]hstack=inputs=3,format=yuv420p[v]" \
  -map "[v]" -r 60 -c:v libx264 -preset slow -crf 21 -movflags +faststart "$OUT/options.mp4"
ffmpeg -y -loglevel error -i "$OUT/options.mp4" -vf "select='eq(n,72)'" -frames:v 1 -update 1 "$OUT/options.png"
echo "Wrote $OUT/options.mp4 and $OUT/options.png"
