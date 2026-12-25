#!/usr/bin/env bash
# Answers a card in a copy of the packaged game, with a stand-in for Anki: see CardCheck in src/test.
# Needs a screen (or xvfb-run) and ./gradlew :desktop:jpackageImage :desktop:testClasses before.
# Usage: desktop/check-package.sh <folder for screenshots and log>
# On Windows, SOFTWARE_GL can name an opengl32.dll to use instead of the graphics driver's.
set -euo pipefail
out=$(mkdir -p "$1" && cd "$1" && pwd)
cd "$(dirname "$0")/build"

rm -rf check && cp -r "jpackage/Cram Dungeon" check
if [ -d check/lib/app ]; then
    app=check/lib/app start="check/bin/Cram Dungeon" folder=$out
else
    app=check/app start="check/Cram Dungeon.exe" folder=$(cygpath -w "$out")
    if [ -n "${SOFTWARE_GL:-}" ]; then
        cp "$SOFTWARE_GL" check/
    fi
fi
cp -r classes/java/test "$app/check"
mkdir "$app/home"
# the same program with another start, and settings of its own
sed -i 's/^app\.mainclass=.*/app.mainclass=com.cramdungeon.desktop.CardCheck/
s/^\[JavaOptions\].*/&\njava-options=-Duser.home=$APPDIR\/home/
0,/^app\.classpath=/s//app.classpath=$APPDIR\/check\n&/' "$app/Cram Dungeon.cfg"
unset XDG_DATA_HOME

result=0
"./$start" "$folder" || result=$?
cat "$out/log.txt" || echo "the game didn't start"
exit $result
