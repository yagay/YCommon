#!/usr/bin/env python3
"""An overload that changes parameter or result types must not pass compatibility verification."""
from pathlib import Path
import sys
sys.path.insert(0,str(Path(__file__).resolve().parent.parent / "common-build"))
from abi_guard import read_surface, missing_signatures

def api(declaration, descriptor, extra=""):
    return f"Compiled from \"Fixture.java\"\npublic class Fixture {{\n  {declaration};\n    descriptor: {descriptor}\n{extra}}}\n"

old=read_surface(api("public java.lang.String pick(int)", "(I)Ljava/lang/String;"), ["Fixture"])
assert not missing_signatures(old,old)
assert missing_signatures(old,read_surface(api("public java.lang.String pick(long)", "(J)Ljava/lang/String;"), ["Fixture"]))
assert missing_signatures(old,read_surface(api("public int pick(int)", "(I)I"), ["Fixture"]))
assert not missing_signatures(old,read_surface(api("public java.lang.String pick(int)", "(I)Ljava/lang/String;",
    "  public int other();\n    descriptor: ()I\n"), ["Fixture"]))
print("AAR signature guard regression passed")
