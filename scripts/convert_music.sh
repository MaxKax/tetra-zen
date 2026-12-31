#!/bin/bash
# Converts a track for the app: convert_music.sh source target.ogg
# Trims silence at both ends and applies one fixed gain to reach -26 LUFS, so the dynamics stay.
set -euo pipefail
trim="silenceremove=start_periods=1:start_threshold=-60dB:start_silence"
filter="$trim=0.2,areverse,$trim=0.5,areverse"
loudness=$(ffmpeg -hide_banner -nostats -i "$1" -map 0:a -af "$filter,ebur128" -f null - 2>&1 |
  awk '$1=="I:"{i=$2} END{print i}')
gain=$(awk -v i="$loudness" 'BEGIN{print -26-i}')
ffmpeg -v error -y -i "$1" -map 0:a -map_metadata -1 -af "$filter,volume=${gain}dB" \
  -ar 44100 -ac 2 -c:a libvorbis -b:a 96k "$2"
