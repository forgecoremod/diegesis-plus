# Diegesis+

**Diegesis+** is a client-side quality-of-life addon for **Diegesis** and the **Hands-On** mod suite (*Hands-On Vanilla*, *Hands-On Delight*, and *Hands-On Let's Do*). It gives you quick control over 3D station mode, camera framing, transition speed, and 3D recipe book interactions without touching server logic.

## Features

- **Instant 3D / Vanilla Switching:** Toggle between 3D Hands-On mode and classic menus globally (`K`), per block (`Shift + K`), or for a single click (`Hold Left Alt + Right-Click`) without breaking block placement on stations.
- **Per-Block & Per-Mod Exclusions:** Searchable list of registered 3D stations (or all blocks) to choose exactly which blocks always open in vanilla menus.
- **Recipe Display Modes:** Choose between **3D Book**, **JEI/EMI**, or **Book + JEI/EMI** with automatic framing adjustments.
- **Camera & Book Customization:** Ready-made presets (*Default*, *Snappy*, *Static*, *Instant*) plus manual controls for transition speed, framing offset (`0-25%`), left/right station side in 3D Book mode (with symmetric book mirroring), static non-floating book mode, instant book opening, and controlled one-page-per-scroll protection.
- **Live In-Station Controls:** Adjust station side, offset, and book toggles right inside 3D mode with `Alt + K` or `Alt + Arrows`.
- **Upgraded 3D Recipe Book:**
  - Click once to pin a recipe on the right page, click again to craft, with a compact hover hint above the book.
  - **Left-Click** an ingredient without an in-book recipe to open its recipe in JEI/EMI.
  - **Right-Click** an ingredient or output to filter its uses inside the 3D book (or open uses in JEI/EMI when none exist / with `Shift`).
- **Flexible Settings Button:** Place the quick-access button in the inventory, in the pause menu (aligned next to Options), or hide it completely and use NeoForge's Mods Config screen or a keybind.

## Default Controls

| Key | Action |
| :--- | :--- |
| `K` | Toggle 3D / Vanilla mode globally |
| `Shift + K` | Toggle 3D / Vanilla mode for the block you are looking at |
| `Hold Left Alt + Right-Click` | One-time mode override for the clicked station |
| `Alt + K` (in 3D mode) | Open / close the live camera & book bar |
| `Alt + Arrows` / `Alt + R` (in 3D mode) | Adjust framing side & offset / reset |

All keybindings can be rebound in Minecraft's standard Controls menu.

## Requirements

- **Client-side only** (safe to use on multiplayer servers without installing it on the server)
- Minecraft **1.21.1** + **NeoForge**
- **Diegesis** (required)
- **Hands-On Vanilla / Delight / Let's Do** & **JEI / EMI** (optional)

## Links

- **GitHub:** https://github.com/forgecoremod
- **Modrinth:** https://modrinth.com/user/ForgeCore
- **CurseForge:** https://www.curseforge.com/members/forgecore/projects
