# Sumo Arena Configuration

Sumo arenas are configured using individual YAML files in this directory. Each arena file represents a single sumo arena.

## Arena Types

- **type1**: 1v1 arena (2 players, 2 spawns)
- **type2**: 4 FFA arena (4 players, 4 spawns)

## Creating Arenas

### Using Command (Recommended)

Use the in-game command to create arena configurations:

```
/mg sumo create <ARENANAME> <ARENATYPE>
```

Example:
```
/mg sumo create my_arena type1
/mg sumo create ffa_arena type2
```

This will create a template file that you can then edit with the correct world name, spawn locations, and platform coordinates.

### Manual Creation

Create a `.yml` file in this directory with the following structure:

```yaml
world: "your_world_name"
spawns:
  - x: 100.5
    y: 64.0
    z: 100.5
    yaw: 90.0
    pitch: 0.0
  # Add more spawns based on arena type (2 for type1, 4 for type2)
platform:
  corner1:
    x: 110
    z: 110
  corner2:
    x: 140
    z: 140
  floor_y: 63
  dq_y: 10
```

## Configuration Fields

- **world**: The name of the world where the arena is located (must be unique per arena, cannot be "world")
- **spawns**: List of spawn locations for players
  - **x, y, z**: Coordinates (use .5 for center of block)
  - **yaw**: Horizontal rotation (0-360)
  - **pitch**: Vertical rotation (-90 to 90)
- **platform**: Platform configuration
  - **corner1/corner2**: Two opposite corners defining the platform area (use block coordinates)
  - **floor_y**: The Y level of the platform blocks (1 less than F3 Y when standing on platform)
  - **dq_y**: Disqualification height (players lose if their Y < dq_y)

## Important Notes

1. Each arena must have a unique world name
2. The world name cannot be "world" (use a dedicated world)
3. After creating/editing arena files, use `/mg reload` to load them
4. Arena type is determined by spawn count (2 = type1, 4 = type2)
