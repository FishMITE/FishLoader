"""Compare public/protected advancement signatures in two compiled workspaces."""
from pathlib import Path
import subprocess
import sys

patterns = [
    "minecraft/advancements/**/*.class",
    "minecraft/server/*Advancement*.class",
    "minecraft/server/commands/AdvancementCommands*.class",
    "minecraft/data/advancements/Advancement*.class",
    "neoforged/neoforge/common/extensions/IAdvancement*.class",
    "neoforged/neoforge/common/extensions/Advancement*.class",
    "neoforged/neoforge/event/entity/player/AdvancementEvent*.class",
]


def signatures(root):
    files = sorted({p for pattern in patterns for p in (root / "net").glob(pattern)})
    if not files:
        sys.exit(f"Compile classes first: {root}")
    result = {}
    for start in range(0, len(files), 100):
        output = subprocess.check_output(
            ["javap", "-protected", *files[start:start + 100]], text=True)
        current = None
        for line in output.splitlines():
            if line.endswith("{"):
                current = None
                if line.startswith(("public ", "protected ")):
                    name = next(part for part in line.split() if part.startswith("net.")).split("<")[0]
                    current = result.setdefault(name, {line})
            elif current is not None and line.startswith("  "):
                current.add(line.strip())
    return result


fish = signatures(Path("build/modules/fish-highway/classes/java/main"))
neo = signatures(Path(sys.argv[1]) / "projects/neoforge/build/classes/java/main")
for label, source, target in [("missing", neo, fish), ("extra", fish, neo)]:
    for name in sorted(source):
        if name not in target:
            print(label, "type", name)
        else:
            for member in sorted(source[name] - target[name]):
                print(label, name, member)
print("NeoForge", len(neo), "FishLoader", len(fish), "identical",
      sum(neo[name] == fish.get(name) for name in neo))
