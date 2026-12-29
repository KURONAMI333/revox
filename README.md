# ReVox

Realtime 1/16 voxelization, shared weather-driven wind simulation, and greedy meshing library for Minecraft.

Installing ReVox on its own makes no changes to vanilla gameplay, visuals, or world saves. It provides the shared core engine and public API used by dependent mods such as Voxel Sway.

## Architecture

- **`core/`**: Pure Java 17 simulation, 1/16 re-voxelization (`BannerHeightField`, `LineVoxelizer`, `BoxVoxelizer`, `CapeHeightField`), greedy meshing (normal + monochromatic shadow silhouette), wind field, and frame budget manager. Zero Minecraft or loader dependencies.
- **Loader adapters (`common/`, `neoforge/`, `fabric/`, `mc-1.20.1/`, `mc-26.3/`)**: Thin client-only extract/emit bridges, shader detection, and shared client config. Zero mixins, harmless on dedicated servers.

## License

All Rights Reserved. Free to put in any modpack, on any platform, monetised or not - no permission needed, no credit required. Source is published so you can read exactly what it does. See [LICENSE](LICENSE).

## Bugs & Questions

Comment on the CurseForge page, or DM [@kuronami333 on X](https://x.com/kuronami333).
