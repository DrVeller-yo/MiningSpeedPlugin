# MiningSpeed

Paper plugin for Minecraft 26.4.1. It slows down block breaking for all players.
You can set one default multiplier and a different multiplier for single block types.

## Build

Needs JDK 25.

```
./gradlew build
```

The jar is in `build/libs/MiningSpeed-1.0.0.jar`. Put it in the server `plugins/` folder.

## Config

`plugins/MiningSpeed/config.yml`:

```yaml
break-speed-multiplier: 0.5
block-multipliers:
  stone: 0.25
  deepslate: 0.15
```

- `break-speed-multiplier` is the default multiplier for all block types.
- `block-multipliers` sets a multiplier for one block type. The key is the block ID.
  A block listed here uses its own multiplier instead of the default value.
- `1.0` = normal speed
- `0.5` = two times slower
- `0.25` = four times slower

## Commands

Works from the console and in game. Permission: `miningspeed.admin` (default: op).

- `/miningspeed status` - show the default multiplier and the block multipliers
- `/miningspeed set <multiplier>` - set the default multiplier and save it to the config
- `/miningspeed set <block> <multiplier>` - set the multiplier for one block type and save it to the config
- `/miningspeed remove <block>` - remove the multiplier for one block type
- `/miningspeed reload` - reload the config

All multipliers must be between 0.01 and 100.0.

Aliases: `/mspeed`, `/digspeed`.
