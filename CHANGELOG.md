# Changelog

## 1.1.0 - 2026-12-18

Paper 26.3 compatibility release. No config, arena, stats or placeholder changes.

### Changed
- Build target: Paper API `26.3.build.277-stable`, Java 25 (was Paper API 1.20.4, Java 17).
- `plugin.yml`: `api-version` is now `26.3`; plugin version is taken from the Maven project version.
- Low Gravity round mode uses `PotionEffectType.JUMP_BOOST` (the old `JUMP` constant no longer exists in the 26.3 API).
- Max-health resets read the `MAX_HEALTH` attribute instead of the deprecated `Damageable#getMaxHealth()`.
- Build plugins updated: maven-compiler-plugin 3.14.1, maven-shade-plugin 3.6.1.

### Compatibility
- Requires Paper 26.3+ and Java 25+. Does not load on Paper 1.21.x; roll back to 1.0.0 there.
- `config.yml`, `arenas/**`, `itempools/pillars.yml`, `stats.yml`, commands, permissions and placeholders are unchanged.

## 1.0.0
- Initial release (Sumo, Pillars of Fortune).
