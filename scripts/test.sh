#!/bin/bash
# Runs all tests without Android, one group per CPU core at a time.
set -euo pipefail
cd "$(dirname "$0")/.."
src=app/src/io/github/maxkax/tetrazen

classes=$(mktemp -d)
export classes
trap 'rm -rf "$classes"' EXIT
javac -encoding UTF-8 -d "$classes" $src/core/*.java $src/net/*.java $src/render/*.java \
  $src/TouchGestures.java $(find test -name '*.java')

group() {
  timeout 180 java -Xmx256m -Djava.awt.headless=true -cp "$classes" Tests "$1" && return
  [ $? = 124 ] && echo "FAILED $1: stopped after 180 s"
  return 1
}
export -f group

failed=0
# lan measures real time, so it runs alone before the groups that need a lot of CPU.
group lan || failed=1
groups="edge zen render srs movement scoring gestures modes keys lessons training random vs
  bot4 bot3 bot2 bot1 replay tetrio"
printf '%s\n' $groups | xargs -P "$(nproc)" -I{} bash -c 'group {}' || failed=1
python3 scripts/check_translations.py || failed=1

if [ $failed = 0 ]; then
  echo "All tests passed"
else
  echo "Tests failed"
  exit 1
fi
