# Pillars Arena Configuration

Each arena is stored as its own YAML file in this directory.

## Creating Arenas

Use the in-game command to create new arenas:
```
/mg pillars create <ARENANAME> <ARENATYPE>
```

Arena types:
- `type1` - 1v1 (2 spawns)
- `type2` - 4 FFA (4 spawns)
- `type3` - 8 FFA (8 spawns)
- `type4` - 16 FFA (16 spawns)

## Arena File Format

Each arena file should have the following structure:

```yaml
world: "pillars_<arenaname>"  # World name (MUST be unique and cannot be "world")
spawns:
  - x: 100.5
    y: 80.0
    z: 100.5
    yaw: 0.0
    pitch: 0.0
  # ... more spawns based on arena type
dq_y: 0  # Y level below which players are eliminated
```

## Notes

- Each arena must use its own dedicated world
- World names cannot be "world" (case-insensitive)
- Each arena must have a unique world name
- After editing arena files, use `/mg reload` to load changes
