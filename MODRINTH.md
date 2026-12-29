# Create Aeronautics for Fabric 26.3 — unofficial port

**Create Aeronautics** (Sable + Simulated + Offroad + Aeronautics) in one JAR for **Minecraft 26.3 (Fabric)**.

> ⚠️ **This is an unofficial port.** It is not affiliated with or endorsed by the original authors. Please do not report problems with this port to them — use the [issues of this repository](https://github.com/Aeronautics-26/Simulated-Project/issues).

## Credits

- **Original mods:** Simulated Team and Creators of Aeronautics (Simulated, Create Aeronautics, Offroad); **Sable** — RyanHCode; vendored Porting Lib — Fabricators of Create.
- **Fabric 26.3 port:** [RhysSullivan](https://github.com/RhysSullivan) — an unofficial port made for one private server. Sources and releases: https://github.com/RhysSullivan/aeronautics-fabric-26.3
- Changes made for 26.3 are described in the `PORT-26.3*.md` notes inside each module.

## What is inside

`create-simulated-bundled-fabric-26.3-1.3.0.jar` contains:

- **Simulated** — the core: physics contraption assembly, redstone components, tools (physics staff, plunger launcher, glue, ropes, etc.);
- **Aeronautics** — flight: hot air, propellers, levitite, etc.;
- **Offroad** — land vehicles: wheel mounts, tires, borehead bearing.

**Sable is required separately** (it carries **Veil** `4.3.2-port.1+mc26.3` inside): install `sable-fabric-26.3-2.0.3-fabric.1.21.11-port.jar` alongside this jar. The bundle does not contain Sable.

## Requirements

| Component | Version |
|---|---|
| Minecraft | 26.3 |
| Fabric Loader | ≥ 0.20.1 |
| Java | ≥ 25 |
| Fabric API | 26.3 (e.g. 0.166.2+26.3) |
| Create (Create Fly) | 6.0.9 (e.g. 6.0.9-2 for 26.3) |

Optional, tested with this port: Sodium 0.9.2–0.9.4, JEI 31.18–31.25 (+ `mezz_config`), Steam 'n' Rails 1.7.4.1.

Always install `sable-fabric-26.3-2.0.3-fabric.1.21.11-port.jar` (Sable with Veil). Then add either `create-simulated-bundled-fabric-26.3-1.3.0.jar` (Simulated + Offroad + Aeronautics in one jar) or the per-module jars `simulated`, `offroad`, `aeronautics`.

## Important: the art is not bundled

The original textures, models and sounds (All Rights Reserved) are not included in this repository or in the build. On first start the port downloads them from the official Create Aeronautics 1.3.0 release on Modrinth and reads them at run time — so **the first launch needs an internet connection**.

## Licences

Each part keeps its own licence.

| Part | Licence |
|---|---|
| `aeronautics/`, `simulated/`, `offroad/` (code) | MIT |
| `sable/` | PolyForm Shield 1.0.0 |
| `sable/src/main/resources/natives/sable_rapier/` | Rapier, Apache-2.0 |
| `portinglib/` | see `portinglib/LICENSE` and `portinglib/NOTICE.md` |
| `simulated/src/main/java/com/tterrag/registrate/` | MPL-2.0 |
| Veil | see the Veil licence |

The changes made for this port are offered under the same licence as the files they are in.

<details>
<summary><b>Original Create Aeronautics description (from Modrinth)</b></summary>

# Create Aeronautics

Build anything from airships to planes and cars!

Create Aeronautics expands on the systems of Create to enable players to build all types of vehicles and physics
contraptions using Sable. It features content and blocks for building anything from planes, drones, and hot-air
balloons, to cars, trucks, and whimsical gizmos.

It contains 3 "sections" of content:

- **Simulated** is the core of the project. It provides assembly, redstone components, and all tools necessary for
  interacting with simulated contraptions.
- **Aeronautics** enables all manner of flying contraptions with hot air, propellers, and magic floating rocks.
- **Offroad** allows you to put almost anything that looks like a wheel to use in making land vehicles.

## Dependencies

❗ You must have both Sable and Create installed to play Create Aeronautics. ❗

- https://modrinth.com/mod/create
- https://modrinth.com/mod/sable

## ⚠️ Known Incompatibilities

- Aeronautics currently has visual issues when used with Iris Shaders.

</details>
