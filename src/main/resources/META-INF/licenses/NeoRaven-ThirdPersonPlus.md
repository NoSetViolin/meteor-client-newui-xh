# 3rd Person+ source attribution

The time-based trailing camera and optional first-person yaw/pitch smoothing are
adapted from Matr1ze/NeoRaven, commit `5206cbb161cba2cced9324e7aa773df403ab196d`,
`src/main/java/xyz/daikirai/module/render/CameraModule.java`.
Repository: https://github.com/Matr1ze/NeoRaven

NeoRaven is licensed under GNU GPL version 3. The project's bundled GPL-3.0
license applies to this derivative. Original authors and contributors retain
their copyright. Upstream describes its CameraModule as a port of Onyx's camera.

Preserved algorithms: exponential easing with a smoothing-percent × 400 ms time
constant, shortest-path yaw interpolation, a six-block trailing limit, and reset
after movement exceeding eight blocks. Local adaptations use the native camera
anchor and collision queries instead of legacy GL translations or reflection.
Height, independent third-person FOV, bounded internal trailing state, lifecycle
resets and module priority handling are local additions.
