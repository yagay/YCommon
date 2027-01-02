#!/usr/bin/env python3
"""Guard known newer Java platform calls in the API 29 production source packs."""
from pathlib import Path
import re

root = Path(__file__).resolve().parent.parent
java_unsupported = re.compile(r'\b(?:List|Set|Map)\s*\.\s*(?:of|copyOf)\s*\(|\.\s*isBlank\s*\(|\bFiles\s*\.\s*(?:readString|writeString)\s*\(')
kotlin_unsupported = re.compile(r'\b(?:List|Set|Map)\s*\.\s*(?:of|copyOf)\s*\(|\bFiles\s*\.\s*(?:readString|writeString)\s*\(')
errors = []
source_roots = (
    'common-hook/src/main/java', 'common-media/src/main/java', 'common-media/src/android/java',
    'common-ui/src/main/java', 'common-services/src/main/java', 'common-services/src/android/java',
    'common-core/src/main/java', 'common-core/src/android/java', 'common-hook-modern/src/main/java',
    'common-dexkit/src/main/java', 'common-web/src/main', 'common-androidx/src/main',
    'common-compose/src/main', 'common-files/src/main', 'common-sync/src/main',
    'common-security/src/main', 'common-package/src/main',
)
for source_root in source_roots:
    base = root / source_root
    if not base.exists():
        continue
    for path in sorted(list(base.rglob('*.java')) + list(base.rglob('*.kt'))):
        pattern = java_unsupported if path.suffix == '.java' else kotlin_unsupported
        for line, source in enumerate(path.read_text(encoding='utf-8').splitlines(), 1):
            if pattern.search(source):
                errors.append(f'{path.relative_to(root)}:{line}: newer Java platform call')
if errors:
    raise SystemExit('\n'.join(errors))
print('API 29 Java runtime-call guard passed')
