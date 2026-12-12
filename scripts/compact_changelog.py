#!/usr/bin/env python3
"""Normalize current-version notes without silently dropping facts.
Use '- **主题**：精简变化' for automatic latest-entry-wins topic merging.
Only current version is normalized; historical releases are preserved byte-for-byte.
"""
import argparse
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
MAX_BULLETS = 12
MAX_CHARS = 150

def compact(text):
    match = re.search(r'^## (v?\d[^\n]*)\n', text, re.M)
    if not match:
        raise ValueError('Missing version heading')
    end = re.search(r'^## ', text[match.end():], re.M)
    stop = match.end() + end.start() if end else len(text)
    body = text[match.end():stop]
    items = []
    keys = set()
    seen = set()
    for line in body.splitlines():
        line = line.strip()
        if not line or line.startswith('### ') or line == '---':
            continue
        if not line.startswith('- '):
            raise ValueError('Current notes must be concise bullets; merge prose explicitly, do not truncate it')
        entry = line[2:].strip()
        keyed = re.match(r'\*\*([^*]+)\*\*[：:]\s*(.+)', entry)
        key, content = (keyed.group(1), keyed.group(2)) if keyed else (None, entry)
        # The current version is maintained newest-first. Keep the first fact for a topic.
        if (key and key in keys) or content in seen:
            continue
        if len(content) > MAX_CHARS:
            raise ValueError(f'Bullet exceeds {MAX_CHARS} characters; rewrite rather than cutting facts: {content[:30]}')
        if key:
            keys.add(key)
        seen.add(content)
        items.append('- ' + entry)
    if not items or len(items) > MAX_BULLETS:
        raise ValueError(f'Keep 1..{MAX_BULLETS} topic bullets; combine related changes before release')
    normalized = '\n### 本版摘要\n' + '\n'.join(items) + '\n\n'
    return text[:match.end()] + normalized + text[stop:]

def public_text(text):
    return text

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    parser.add_argument('--write', action='store_true')
    args = parser.parse_args()
    path = ROOT / 'CHANGELOG.md'
    original = path.read_text(encoding='utf-8')
    normalized = compact(original)
    if args.check and normalized != original:
        raise SystemExit('Run python3 scripts/compact_changelog.py --write')
    if args.write:
        path.write_text(normalized, encoding='utf-8')
    print('Current release notes compact: duplicate topics merged, history preserved')

if __name__ == '__main__':
    main()
