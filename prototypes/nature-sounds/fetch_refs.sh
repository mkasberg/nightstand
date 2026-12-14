#!/bin/sh
# Downloads the reference field recordings (Radio Aporee, via archive.org) listed in references.json into refs/,
# as 150 s, 44.1 kHz stereo WAVs for analyze.py. refs/ is git-ignored: the recordings are for measuring, not shipping.
set -e
cd "$(dirname "$0")"
mkdir -p refs
python3 -c 'import json; [print(r["name"], r["id"], r["file"]) for r in json.load(open("references.json"))]' |
while read -r name id file; do
  [ -f "refs/$name.wav" ] && continue
  echo "fetching $name"
  # The first ~9 MB is plenty for 150 s.
  curl -sL -A 'sound-research-script/0.1' -r 0-9000000 -o "refs/$name.mp3" "https://archive.org/download/$id/$file"
  ffmpeg -nostdin -v error -y -i "refs/$name.mp3" -t 150 -ar 44100 -ac 2 "refs/$name.wav" && rm "refs/$name.mp3"
done
