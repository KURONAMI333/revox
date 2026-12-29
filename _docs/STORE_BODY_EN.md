Shared realtime 1/16 re-voxelization, wind simulation, and greedy meshing library that lets dependent mods turn continuous motion into crisp axis-aligned voxel geometry.

Installing this library on its own makes no changes to vanilla gameplay, visuals, or world saves. Add it when required by a dependent mod such as Voxel Sway.

## Features

- **1/16 world-grid re-voxelization** — Discretizes simulated cloth, pendulums, ropes, and rigid shapes onto the 1/16 pixel grid with hysteresis to suppress flickering in gentle wind.
- **Shared weather-driven wind field** — Provides spatially coherent gusts, rain and thunder scaling, and sky-light indoor occlusion so every dependent mod responds to the same breeze.
- **Greedy meshing and shadow silhouettes** — Merges coplanar faces with full-color shading for normal rendering and monochromatic silhouettes during shader shadow passes.
- **Frame-budget and distance LOD control** — Automatically steps update cadence and holds static shapes across distance tiers via a single shared configuration file (`revox-client.toml` / `revox.json`).
- **Shader-aware rendering** — Detects active shader packs and switches between vanilla-matched shading and true face normals automatically.

## Compatibility and limits

- Makes zero modifications to vanilla blocks, entities, particles, or mixins.
- Safe to leave installed alongside servers that do not have it.
- On its own, does not alter any vanilla visuals; install a dependent mod to see effects in-game.

<p><a href="https://www.patreon.com/KURONAMI333"><img src="https://media.forgecdn.net/attachments/description/1564253/description_0b5d69f3-bf0d-4a38-8894-6883abaa65e9.png" width="250" height="100" alt="Support my mods on Patreon"></a> <a href="https://x.com/kuronami333"><img src="https://media.forgecdn.net/attachments/description/1564253/description_0ed421f9-f6e1-4334-8e1e-fac25c804fe6.png" width="250" height="100" alt="Follow @kuronami333 on X"></a> <a href="https://www.youtube.com/channel/UCoimycJCVZmxNKyX9Vr7Apg"><img src="https://media.forgecdn.net/attachments/description/1564253/description_b953be14-e0c1-4290-b5d3-5ae75107ce90.png" width="250" height="100" alt="Watch KURONAMI on YouTube"></a></p>

<p><img src="https://media.forgecdn.net/attachments/description/1537959/description_582d8b5a-1840-40ee-b403-c361b7f74006.png" alt="Need a custom mod?" width="776" height="95"></p>

<p align="center" style="text-align: center;">Paid commissions for videos, streams and servers. Send me your idea: <a href="mailto:kuronami.mods@gmail.com">kuronami.mods@gmail.com</a></p>

<p><img src="https://media.forgecdn.net/attachments/description/1537959/description_a7712950-22d2-40cb-94f6-b8edc51870b9.png" alt="" width="776" height="56"></p>

All Rights Reserved. Free to put in any modpack, on any platform, monetised or not - no permission needed, no credit required. Source is published so you can read exactly what it does.
Bugs and questions: comment on the CurseForge page, or DM [@kuronami333 on X](https://x.com/kuronami333).
Source code: https://github.com/KURONAMI333/revox
