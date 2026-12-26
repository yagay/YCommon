"""During the 1.x migration, the reusable tracker must never edit or repin consumers."""
from pathlib import Path
root=Path(__file__).resolve().parents[1]
workflow=(root/".github/workflows/track-consumer.yml").read_text()
assert "workflow_call:" in workflow and "contents: read" in workflow
assert "git push" not in workflow and "contents: write" not in workflow and "actions/checkout" not in workflow
assert "Automatic old consumer repinning is disabled" in workflow
print("Legacy consumer repinning is paused; no consumer write path")
