"""Parse Maven build.log and emit GitHub error annotations with full messages."""
import re

lines = open('build.log', errors='replace').read().splitlines()
pat = re.compile(r'^\[ERROR\] (.*?\.java):\[(\d+),(\d+)\] (.*)$')
count = 0
for i, line in enumerate(lines):
    m = pat.match(line)
    if not m:
        continue
    path, row, col, msg = m.groups()
    j = i + 1
    while j < len(lines) and lines[j].startswith('[ERROR]   '):
        msg += ' | ' + lines[j][8:].strip()
        j += 1
    path = re.sub(r'^.*?/idk/idk/', '', path)
    msg = msg.replace('\n', ' ')[:500]
    print(f'::error file={path},line={row}::{msg}')
    count += 1
    if count >= 25:
        break
if count == 0:
    for line in lines:
        if line.startswith('[ERROR]'):
            print('::error::' + line[8:300])
            break
