# Template Worlds

Place your blank/void world templates here to be packaged with the plugin.

## Structure

```
templateworlds/
└── your_template_name/     # Name this folder whatever you want
    ├── level.dat           # World data file
    ├── region/             # Region files
    │   └── ...
    ├── data/               # Data files
    │   └── ...
    └── ... (other world files)
```

## Usage

1. Create a blank void world (using WorldEdit, MCEdit, or manually)
2. Copy the entire world folder to `src/main/resources/templateworlds/`
3. Rename it to match what you'll use in `arenas/pillars.yml`

Example:
- Folder: `src/main/resources/templateworlds/pillars_template/`
- Config: `template_world: "pillars_template"`

## Notes

- The template world will be automatically extracted from the plugin JAR on first use
- It will be placed in your server's world container directory
- Each match creates a fresh copy from the template
