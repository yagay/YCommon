#!/usr/bin/env python3
"""Guard known newer Java platform calls in the API 29 production source packs."""
from pathlib import Path
import re

root = Path(__file__).resolve().parent.parent
unsupported = re.compile(r'\b(?:List|Set|Map)\s*\.\s*(?:of|copyOf)\s*\(|\.\s*isBlank\s*\(|\bFiles\s*\.\s*(?:readString|writeString)\s*\(')
errors = []
for source_root in ('common-hook/src/main/java', 'common-media/src/main/java', 'common-ui/src/main/java', 'common-services/src/main/java', 'common-services/src/android/java', 'common-core/src/main/java', 'common-core/src/android/java', 'common-hook-modern/src/main/java', 'common-dexkit/src/main/java'):
    for path in sorted((root / source_root).rglob('*.java')):
        for line, source in enumerate(path.read_text().splitlines(), 1):
            if unsupported.search(source):
                errors.append(f'{path.relative_to(root)}:{line}: newer Java platform call')
if errors:
    raise SystemExit('\n'.join(errors))
print('API 29 Java runtime-call guard passed')
