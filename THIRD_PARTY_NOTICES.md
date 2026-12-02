# Third-party notices

## Greedy Meshing Mod

- Version: 0.6.3 (bundled for Minecraft 1.21 through 26.3, 16 builds)
- Author: Sierra
- Source: https://github.com/programmer1o1/GreedyMeshingMod
- License: MIT (see `mc/libs/GreedyMeshing-LICENSE.txt`)
- What is bundled: the unmodified Fabric mod jar, nested under
  `META-INF/jars/` in SpongeRend builds for 1.21–26.3.
- Why: greedy meshing of eligible opaque full cubes reduces terrain geometry
  on Sodium; measured +32% loaded FPS (323 → 426) on the test laptop.
- Disable: set `"enabled": false` in `config/greedy_meshing.json`.
