# Chat Variables

A lightweight client-side Fabric mod that lets you use **variables in Minecraft chat**. Type `<xyz>`, `<health>` or `<held>` and they're filled in with the real values the moment you send the message.

```
You type:   meet me at <xyz> in the <dim>
Others see: meet me at 103 64 -1034 in the Nether
```

## Features

- **21 built-in variables**: coordinates, dimension, biome, health, ping, held item and more
- **Your own variables**: e.g. `<discord>` → `Rogo_2`
- **Works in commands too**: `/msg Steve <xyz>`
- **Copy coordinates key**: one key copies your coordinates to the clipboard (bind it in Controls)
- **Value, sentence or your own text**: `<totems>` can send `7`, `I have 7 totems`, or e.g. `Totems left: 7`, set per variable
- **Choose your style**: `<xyz>`, `{xyz}`, `%xyz%`, `[xyz]`, `:xyz:`, `$xyz`, `${xyz}`, `{{xyz}}` or `#xyz`
- **Safe**: only known variable names are replaced, so `<3` stays `<3`. Type `\<xyz>` to send `<xyz>` literally
- **Settings screen** through Mod Menu
- Nothing is ever sent automatically: it only fills in what you could have typed yourself

## Variables

| Variable | Example |
|---|---|
| `<xyz>` | `103 64 -1034` |
| `<x>` `<y>` `<z>` | `103` |
| `<dim>` | `Nether` |
| `<biome>` | `Soul Sand Valley` |
| `<health>` | `18` |
| `<hunger>` | `20` |
| `<ping>` | `34ms` |
| `<fps>` | `240` |
| `<held>` | `Diamond Sword` |
| `<offhand>` | `Totem of Undying` |
| `<totems>` | `7` |
| `<armor>` | `Helmet 100%, Chest 100%, Legs 100%, Boots 5%` |
| `<armor_helmet>` `<armor_chest>` `<armor_legs>` `<armor_boots>` | `5%` |
| `<looking_at>` | `Obsidian` |
| `<server>` | `play.example.net` |
| `<time>` | `16:52` |

## Commands

| Command | What it does |
|---|---|
| `/chatvariables` | List all variables with their current values (click one to use it) |
| `/chatvariables set <name> <text>` | Create or change your own variable |
| `/chatvariables remove <name>` | Delete one of your variables |
| `/chatvariables style <style>` | Change the variable style, e.g. `{xyz}` |
| `/chatvariables toggle` | Turn the mod on or off |

## Requirements

- Minecraft 26.4.1
- Fabric Loader
- Fabric API
- Mod Menu (optional, for the settings screen)

## Notes

- Settings are stored in `config/chat-variables.json`.

## License

MIT © Rogo

---

*Built with AI-assisted coding. Designed, tested and maintained by Rogo.*

For bugs or suggestions, DM me on Discord: **Rogo_2**
