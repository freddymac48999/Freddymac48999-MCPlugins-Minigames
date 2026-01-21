# Sumo Arena Configuration

Each arena is stored as its own YAML file in this directory.

## Creating Arenas

Use the in-game command to create new arenas:
```
/mg sumo create <ARENANAME> <ARENATYPE>
```

Arena types:
- `type1` - 1v1 (2 spawns)
- `type2` - 4 FFA (4 spawns)

## Arena File Format

Each arena file should have the following structure:

```yaml
world: "sumo_<arenaname>"  # World name (MUST be unique and cannot be "world")
spawns:
  - x: 100.5
    y: 64.0
    z: 100.5
    yaw: 90.0
    pitch: 0.0
  # ... more spawns based on arena type (2 for type1, 4 for type2)
platform:
  corner1:
    x: 110  # Block coordinates (use F3 block coordinates)
    z: 110
  corner2:
    x: 140
    z: 140
  floor_y: 63  # Platform block Y level (1 below F3 Y when standing on platform)
  dq_y: 10     # Disqualification height (player loses if Y < this value)
```

## Notes

- Each arena must use its own dedicated world
- World names cannot be "world" (case-insensitive)
- Each arena must have a unique world name
- Platform coordinates use block coordinates (integer X and Z values from F3)
- `floor_y` should be 1 LESS than what F3 shows for Y when standing on the platform
- `dq_y` is the Y level below which players are eliminated
- After editing arena files, use `/mg reload` to load changes
