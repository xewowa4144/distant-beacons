# Distant Beacons

![Multiple beacons, ~1000 blocks apart each, with voxy](https://cdn.modrinth.com/data/EKfeICoL/images/50a6d18bfb0a7b9613643190763346cbd79f4418.png)

Now beacons can actually be used as markers across players worlds! Distant Beacons extends Minecraft's beacon beam rendering beyond the normal client render distance. This mod looks best with LOD rendering mods such as **[Voxy](https://modrinth.com/mod/voxy)** and **[Distant Horizons](https://modrinth.com/mod/distanthorizons)**. 

| Voxy | Shaders | Beam | Beam Distance | Distant Horizons | Shaders | Beam | Beam Distance |
|------|---------|------|--------------|------------------|---------|------|--------------|
| ON | ON | CUSTOM | 40k+ | ON, 4096 radius | ON | CUSTOM | 90k+ |
| OFF | OFF | VANILLA | 1Mil+ | OFF | OFF | VANILLA | 1Mil+ |
| ON | OFF | VANILLA | 1Mil+ | ON, 4096 radius | OFF | CUSTOM | 64k+ |
| OFF | ON | CUSTOM | 1.5Mil+ | OFF | ON | CUSTOM | 1Mil+ |

Tested on Minecraft 26.2 with `voxy-0.2.19-beta`, `DistantHorizons-3.2.0-b-26.2-fabric-neoforge`, `iris-fabric-1.11.2+mc26.2`, `BSL_v10.1.3.zip shader`.

## Features

- 🔭 **Extreme-distance beacon rendering**  
  Beacon beams remain visible over a million blocks away.

- 💾 **Beacon tracking**  
  Known beacons are stored as persistent server data and restored across server/world restarts.

- 🎨 **Accurate beam colors**  
  Beacon beam sections and colors are retained and reproduced.

- 🌐 **Multiplayer support**  
  v1.2 Added client-side support, mod on the server side is optional, but is recommended to have for best user experience.

## Shader support

![Distant Beacons with BSL shaders](https://cdn.modrinth.com/data/EKfeICoL/images/32b920a839b861f1948ead7718180852b45ed417.png)
<p align="center">Distant Beacons with BSL shader.</p>   

Distant Beacons should work with all shaders out of the box, beam settings might need adjusting to get the desired look. Depending on the shader used beam render distance can be lower, beams hard to see or have visual glitches or not work at all. Switch to a differrent shader if that happens.

## Configuration

Distant Beacons provides an in-game configuration screen through **[Mod Menu](https://modrinth.com/mod/modmenu)**.

![Distant Beacons configuration](https://cdn.modrinth.com/data/EKfeICoL/images/8b2ea0c9ce4927cbb1dfbf196600e2525fe82860.png)

### Width Distance Divisor

Controls how quickly the beam increases in width as the viewing distance increases. Lower values cause the beam to become thicker at shorter distances.

### Width Maximum Multiplier

Controls the maximum thickness multiplier applied to distant beacon beams. Higher values allow beams to become substantially wider at extreme distances.

### Camera Cull Distance

Controls the maximum distance used by the camera culling adjustment for distant beacon rendering. Without the mod the camera culling sets the beacons beam render limit to **2048** blocks, while the mod increases it to **1,048,576** blocks.

### Beam Height

Controls how far upward the remotely rendered beam extends. This can be configured to heights far beyond Minecraft's normal world height, and is needed when beams are very distant.

### Beam Depth

![Beam depth setting showcase](https://cdn.modrinth.com/data/cached_images/d9b4a798c6ee4e22f955bb5fee3c697919aa9006.gif)

Controls how far downward the remotely rendered beam extends below the beacon. This is useful when viewing beacons from extreme distances where the terrain around the beacon is not loaded. 

## Distant Beacons Manager

![Distant Beacons Manager](https://cdn.modrinth.com/data/EKfeICoL/images/1f9ed9ae03539142ddd74da3f1eb53564a4c7367.png)
Beacon Manager provides even greater control over your beacons.

- **Adding fake Beacon Beams**  
  ![Fake beam adding](https://cdn.modrinth.com/data/EKfeICoL/images/dfa918f4d400944938f56c028ce3de51f7235371.png)
Add fake Beacon Beams to any dimension, choose the name, coordinates and color freely.

- **Beacon names**  
![Name this beacon](https://cdn.modrinth.com/data/EKfeICoL/images/286da315902c4f5ddd769abc81635c69d923fdb5.png)
A Name column in the manager. Click a name to edit or clear it. A magnifier in the Name header toggles name search. With it off, clicking Name sorts A to Z or Z to A, unnamed beacons last. Names are saved per server in the cache JSON.

- **Beacons from all dimensions**  
You see beacons from all dimensions on a server with the mod, not only the one you're in. Use the dimension filter to narrow the list.  A magnifier in the dimension header toggles name search. With it off, clicking it changes dimensions, the options are: All, Overworld, Nether and The End.

- **Coordinates**  
Clicking on X, Y or Z buttons allows to sort by ascending or descending order. Click a fake beam's coordinates to change X, Y and Z. It refuses if another beacon is already at that spot. 

- **Real and Fake beacons**  
Sort the Beacons by: All, only Fake or only Real.

- **Beacon Status**  
Sort the Beacons by their status: All, only Disabled or only Enabled. Both Fake and Real Beacon Beams can be Disabled or Enabled.

- **Color Status**
![Change the beam color](https://cdn.modrinth.com/data/EKfeICoL/images/b969b9756a894e785460aa416be33ae3f568a3f9.png)
Real Beacons display color the color they output at each glass block. Fake Beacon Beams only support one color, that can be changed any time by clicking on the color block.
