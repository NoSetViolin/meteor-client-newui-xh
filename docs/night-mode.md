# NightMode

Render → **Night Mode** (`night-mode`, search alias `nightmode`) grades the world
with a blue-violet shadow tint, lower exposure, and slowly drifting, uneven distance
fog. It does not change server time, block light, or other modules' saved settings.
The module is disabled by default.

## Controls

The General group contains strength (default 0.65), blue-to-violet hue (0.3), and
atmosphere fog (on). The initially collapsed Advanced Color/Fog groups expose:

| Setting | Default | Meaning |
|---|---:|---|
| Exposure | -1.15 stops | Exposure adjustment at full strength; warm highlights receive less darkening |
| Tint | 0.45 | Primarily shadows and midtones |
| Sky darkness | 0.35 | Additional depth-masked sky grading |
| Fog density | 1 | Exponential distance extinction |
| Start distance | 0.25 | Fraction of effective render distance |
| Variation | 0.65 | Strength of broad and fine fog patches; zero gives uniform distance fog |
| Flow speed | 0.6 blocks/s | Continuous drift; zero freezes it |

Fog approaches its strong range at 85% of the effective render distance.
Coverage is bounded to retain silhouettes. “Soft distance” comes from reduced
contrast and atmospheric extinction, not a depth-of-field blur.
The standard setting reset and module persistence mechanisms apply.

## Rendering and resource lifetime

- `GameRendererMixin` invokes the renderer after the world draw and before Meteor
  3D overlays and vanilla's hand/HUD depth clear. HUD, menus, the first-person
  hand, and Meteor overlays are not graded by this pass. Vanilla world-rendered
  labels and debug gizmos are already part of the scene and can be graded.
- One same-size color snapshot and one fullscreen grading/fog pass. The snapshot
  and final pass replace color without alpha blending. The sampled main depth
  image is never attached to the effect pass.
- The exact world projection (including view bob, hurt bob, and nausea) and camera
  view rotation reconstruct positions. Minecraft 26.4's reversed Z and both
  device clip-space Z conventions are supported; zero depth identifies the sky.
- Two periodic value-noise octaves (64- and 16-block cell sizes) modulate fog
  density. World coordinates are wrapped in double precision before upload to
  keep noise stable far from the origin. No stochastic frame noise, temporal
  history, volumetric raymarch, extra noise textures, or GPU-to-CPU readback.
- Vanilla's consistent-depth path is requested while the effect is visible,
  including fade-out, so always-on-top gizmos cannot clear the scene depth first.
- Enable/disable transitions last approximately 0.3 seconds. Buffers are allocated
  lazily, reused, recreated on size/format changes, and released after fade-out,
  world reset/disconnect, resource reload, or renderer close. Dimension changes
  reset the effect's transient state. An inactive effect performs no GPU work.
- CPU profiling section: `meteor_night_mode`.

## Compatibility boundaries

| Situation | Behavior |
|---|---|
| Normal Overworld | Grading, sky darkening, distance fog |
| Nether or End | Grading and sky darkening, no additional distance fog |
| Underwater, lava, powder snow | Preserve native environmental fog; no additional distance fog |
| Blindness/darkness blocking the sky | Do not add distance fog |
| No Render → fog | Grading remains; additional distance fog disabled |
| Fullbright / Ambience | Grade the existing rendered result; settings stay unchanged |
| Active Iris shader pack | Grading only, without depth-dependent sky or fog processing |
| No usable depth | Grading-only fallback |

The fog uses the depth supplied by the world renderer. Transparent surfaces
without their own depth contribution (for example certain glass/particle paths)
inherit the opaque surface behind them; this is a screen-space approximation,
not a material-aware volumetric medium. Validate glass, water, clouds and
particles in the actual transparency modes before claiming full compatibility.
Sodium and Iris in-game validation are separate from shader compilation.

## Verification

Build with `./gradlew.bat build --offline`.

Run `./tools/check-night-mode.ps1` for real OpenGL compilation/linking and numerical
regressions using the shipped shaders. It checks the uniform layout, identity at
zero strength, color/alpha preservation, exposure, hue, warm highlight protection,
fog-free near field, distance attenuation, both reversed-depth conventions,
unsupported-depth fallback, deterministic uneven fog, periodic-coordinate seams,
world anchoring across camera motion, sky handling, UV orientation, and resize.
The test context is hidden and does not modify a Minecraft installation.

Run `./tools/check-night-mode.ps1 -BenchmarkSeconds 60` for each of disabled,
grading-only, and grading-plus-fog at 1920×1080 and 2560×1440. After warm-up, each
combination samples for 60 seconds. GPU timer queries include the color copy and
effect passes; the report is `build/reports/night-mode-gpu.md`. Inputs are a
synthetic distant plane, RGBA8 scene targets and D32F depth. These numbers do not
measure Minecraft frame time, render graph overhead, or compatibility. The
disabled timer baseline contains no draws.

### Recorded checks (2026-12-04)

`build --offline` passed, and the new module/renderer/shader were verified in
`meteor-client-26.4-pre-3-local.jar`. The real GPU regression suite passed all
45 assertions on an NVIDIA GeForce RTX 4070 SUPER, driver 621.40.

Each synthetic timing below used 100 warm-up frames and 60 seconds of sampling:

| Resolution | Mode | GPU median | GPU P95 |
|---|---|---:|---:|
| 1920×1080 | Disabled timer baseline | 0.0010 ms | 0.0010 ms |
| 1920×1080 | Copy + grading | 0.0440 ms | 0.0471 ms |
| 1920×1080 | Copy + grading + fog | 0.0809 ms | 0.0819 ms |
| 2560×1440 | Disabled timer baseline | 0.0010 ms | 0.0010 ms |
| 2560×1440 | Copy + grading | 0.0748 ms | 0.0799 ms |
| 2560×1440 | Copy + grading + fog | 0.1372 ms | 0.1403 ms |

The user's existing Minecraft process remained running during this standalone
test. The new build was not installed into that running client. These measurements
meet the shader microbenchmark target on this GPU, not the full in-game acceptance
criteria or a lower-end hardware guarantee.

### Startup regression and fix (2026-12-04)

The first build crashed during `MeteorRenderPipelines` initialization because
`new ColorTargetState(null)` selects a constructor that calls `Optional.of`.
Both NightMode passes now use `ColorTargetState.DEFAULT`: no blending, all RGBA
channels writable. The earlier standalone OpenGL checks did not execute this
Java/Fabric initialization path.

The fixed jar passed an isolated Minecraft 26.4-pre-3 / Fabric 0.20.1 / Java 25
startup on the Vulkan backend. The test loads the actual mod with its mixins,
checks both passes' color-target states and compiles both pipelines using the
game's active backend, then shuts down normally.

To repeat with a complete installed Fabric version:

```powershell
./tools/check-night-mode-startup.ps1 `
    -MinecraftHome 'D:/PCL2CE/.minecraft' `
    -Version '26.4-pre-3-Fabric_0.20.1' `
    -JavaHome 'C:/Program Files/Zulu/zulu-25'
```

The script prints the test PID and unique run directory under
`build/night-mode-startup/`. Success requires `night-mode-startup.ok` in that
directory and normal shutdown; merely launching the process is not a pass.
Inspect `stdout.log`, `stderr.log` and any crash reports on failure. It copies
the built jar and installed Fabric API into the isolated run, uses a synthetic
offline identity, and shares only installed libraries/assets. Offline Realms
authentication errors are expected. It does not replace the user's mod or load
their worlds. The fixture is test-only and is not included in the shipped jar.

### In-game acceptance still required

- Compare plains, forests, builds and mountains at fixed camera positions.
  White blocks must retain detail, warm lights their hue, and nearby players
  their readability; distant fog should have broad, soft density variation.
- Walk/fly/turn/zoom with view bob and hurt bob, cross large world coordinates,
  and inspect leaf edges, glass, water, clouds and the horizon for artifacts.
- Toggle repeatedly, change dimensions, resize, reload resources, leave/rejoin
  worlds and verify settings persistence and release of transient resources.
- Check vanilla and Sodium, then the grading-only Iris shader-pack fallback;
  verify No Render, Fullbright, Ambience, HUD and ESP combinations.
- At fixed resolution, view distance and world scene, warm up and capture 60
  seconds per mode, reporting median/P95 frame times and GPU times if available.
  The 1080p optimization target is about 1 ms incremental GPU time; this is a
  target, not a cross-device guarantee.
