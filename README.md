# BoongleStacker

[![Java](https://img.shields.io/badge/Java-17%2B-FACC15.svg)](https://adoptium.net/)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.18%20--%201.21.x%2B-FACC15.svg)](https://papermc.io/)
[![License](https://img.shields.io/badge/License-MIT-FACC15.svg)](LICENSE)

**BoongleStacker** is a lightweight, 100% configurable item and mob stacking plugin for **Minecraft 1.18 – 1.21.x+** (Spigot, Paper, Purpur). Dropped items merge beyond 64 with a floating hologram (`3x Diamond`, `2x &e&lBOOSTER`) preserving custom item names, and mobs stack with fully configurable health and loot multipliers.

---

## Features

- **Item Stacking & Holograms**:
  - Automatically merges identical dropped items within a configurable radius (`merge-radius: 3.5`), supporting stack sizes beyond 64 (up to `10000` or unlimited `-1`).
  - Displays a floating hologram directly above stacked items (`3x Diamond`).
  - **Custom-Named Item Support**: Preserves custom display names and formatting (e.g., `2x &e&lBOOSTER`).
  - Safely splits stacks on player pickup and hopper pickup without item loss.
- **Mob Stacking**:
  - Merges nearby mobs of the same type into a single entity with a floating hologram (`3x Zombie`).
  - **Configurable Health**: Toggle `multiply-health` (`false` = health of 1 mob, `true` = `baseHealth * stackSize`).
  - **Configurable Kill & Loot Mode**: Toggle `kill-entire-stack` (`true` = kill all at once, `false` = kill 1 at a time) and `multiply-loot` (`true` = drop all `Nx` loot & XP, `false` = drop `1x` loot).
  - Blacklist specific entity types (`ENDER_DRAGON`, `WITHER`, `VILLAGER`, etc.) and ignore custom-named mobs.
- **Yellow Accent Theme & Live Controls**:
  - `/boonglestacker toggle <items|mobs>` (`/bs toggle items` / `/bs toggle mobs`) to toggle stacking live.
  - `/boonglestacker reload` (`/bs reload`) to reload configs live.
  - Smart comment-preserving `ConfigUpdater` automatically inserts new config keys on update without losing your settings.

---

## Commands & Permissions

| Command | Aliases | Description | Permission |
| --- | --- | --- | --- |
| `/boonglestacker reload` | `/bs reload`, `/stacker reload` | Reload `config.yml` and `messages.yml` live. | `boonglestacker.admin` |
| `/boonglestacker toggle <items\|mobs>` | `/bs toggle ...` | Toggle item or mob stacking on/off. | `boonglestacker.admin` |
| `/boonglestacker help` | `/bs help` | Show admin command help. | `boonglestacker.admin` |

---

## Building from Source

```bash
git clone https://github.com/boongledevelopment/BoongleStacker.git
cd BoongleStacker
mvn clean test package
```

Output JAR: `target/BoongleStacker-1.0.0.jar`.

---

## License

This project is licensed under the [MIT License](LICENSE).
