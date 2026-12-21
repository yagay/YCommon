#!/usr/bin/env python3
"""Guard known newer Java platform calls in the API 29 production source packs."""
from pathlib import Path
import re

root = Path(__file__).resolve().parent.parent
unsupported = re.compile(r'\b(?:List|Set|Map)\s*\.\s*(?:of|copyOf)\s*\(|\.\s*isBlank\s*\(|\bFiles\s*\.\s*(?:readString|writeString)\s*\(')
errors = []
for pack in ('common-hook', 'common-media', 'common-ui', 'common-services'):
    for path in sorted((root / pack / 'src/main/java').rglob('*.java')):
        for line, source in enumerate(path.read_text().splitlines(), 1):
            if unsupported.search(source):
                errors.append(f'{path.relative_to(root)}:{line}: newer Java platform call')
if errors:
    raise SystemExit('\n'.join(errors))
print('API 29 Java runtime-call guard passed')
