# NightMode source attribution

Parts of NightMode are adapted from Matr1ze/NeoRaven, commit
`5206cbb161cba2cced9324e7aa773df403ab196d`, licensed under GNU GPL version 3.
Repository: https://github.com/Matr1ze/NeoRaven
The GPL-3.0 license distributed with Meteor applies to these derivative files.
Original source authors and contributors retain their copyright.

Sources:

- `render/furiah/module/ambience/AuroraStyle.java`: segmented aurora curtains,
  seeded layout, drifting ribbons, fading upper edge and bright lower edge.
- `assets/onyx/shaders/core/onyx_sky.fsh`: direction-space procedural cloud field.
- `HandOutlineRenderer` and `onyx_hand_aurora.fsh`: isolated hand masks and
  neighbor-sampled contours. The final local variant uses a one-pixel inner edge,
  animated two-color flow and sparse procedural cracks, without the upstream
  dilation, smoothing, broad halo or filled wash. Original upstream comments
  describe origins in the OpenOnyx/Fabric hand-glow shaders.
- `render/WispMotion.java`: smooth seeded drift, Catmull-Rom interpolation,
  continuous trail samples and bounded lifetime/history.
- `render/WeaponWispRenderer.java`: Gaussian light heads, three layered tapered
  ribbons and time-based opacity.

Adaptations replace GLSL 120 uniforms with GLSL 330 uniform blocks and explicit
locations, and replace legacy GL calls with RenderPearl pipelines compatible with
Vulkan/OpenGL. Hand geometry comes from the current game renderer, with independent
left/right masks/bounds. Sky-light coloring and neutral white fog are local work.
No attack networking, combat targets, UI, or unrelated client modules are copied.
