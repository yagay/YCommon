#!/usr/bin/env python3
"""Strict shared catalog coverage + placeholder parity; reusable on a project's res directory."""
import argparse
import re
import xml.etree.ElementTree as ET
from pathlib import Path

parser=argparse.ArgumentParser()
parser.add_argument('--res',type=Path,default=Path(__file__).resolve().parents[1]/'common-core/src/main/res')
parser.add_argument('--filename',default='ycommon_strings.xml')
parser.add_argument('--locales',nargs='+',default=['b+zh+Hans','b+zh+Hant','ja','ko','de','fr','es','pt','ru'])
args=parser.parse_args()
def read(path):
    result={}
    for x in ET.parse(path).getroot().findall('string'):
        if x.get('translatable')=='false': continue
        name=x.attrib['name']
        assert name not in result, f'{path}: duplicate {name}'
        value=''.join(x.itertext()).strip()
        assert value, f'{path}: empty {name}'
        result[name]=sorted(re.findall(r'%(?:\d+\$)?[a-zA-Z]',value))
    return result
base=read(args.res/'values'/args.filename)
for lang in args.locales:
    file=args.res/('values-'+lang)/args.filename
    found=read(file)
    assert found==base, f'{file}: missing={base.keys()-found.keys()}, extra={found.keys()-base.keys()}, placeholder mismatch={sorted(k for k in base.keys()&found.keys() if base[k]!=found[k])}'
print(f'Locale coverage: {len(base)} keys, {len(args.locales)+1} complete catalogs')
