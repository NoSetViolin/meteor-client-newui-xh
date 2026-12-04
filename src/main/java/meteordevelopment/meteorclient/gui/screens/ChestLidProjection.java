/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */
package meteordevelopment.meteorclient.gui.screens;

import net.minecraft.client.Camera;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Matrix3f;
import org.joml.Vector2f;
import org.joml.Vector4f;

/** Project a small plane at the moving lid's centre into scaled GUI coordinates. */
final class ChestLidProjection {
    private static final float CARD_SCALE = 1.50f;
    final Matrix3f plane = new Matrix3f();
    private final Matrix3f inverse = new Matrix3f();
    private final Matrix3x2f tangent = new Matrix3x2f();
    private final Matrix4f cameraMatrix = new Matrix4f();
    private final Vector4f center = new Vector4f(), right = new Vector4f(), down = new Vector4f();

    boolean update(Camera camera, Vec3 blockCenter, Direction facing, boolean paired, float openness,
                   int width, int height, int cardWidth, int cardHeight) {
        double frontX = facing.getStepX(), frontZ = facing.getStepZ();
        double angle = (1 - Math.pow(1 - openness, 3)) * Math.PI / 2;
        // Vanilla hinge is at the back edge, nine sixteenths of a block above the base.
        double offset = -0.4375 + 0.46 * Math.cos(angle) + 0.14 * Math.sin(angle);
        Vec3 relative = blockCenter.add(frontX * offset, 0.5625 + 0.46 * Math.sin(angle) - 0.14 * Math.cos(angle), frontZ * offset)
            .subtract(camera.position());
        camera.getViewRotationProjectionMatrix(cameraMatrix);
        cameraMatrix.transform(center.set((float) relative.x, (float) relative.y, (float) relative.z, 1));
        if (center.w < 0.05f) return false;
        double tilt = angle + Math.toRadians(18);
        cameraMatrix.transform(right.set((float) frontZ, 0, (float) -frontX, 0));
        cameraMatrix.transform(down.set((float) (-frontX * Math.cos(tilt)), (float) -Math.sin(tilt), (float) (-frontZ * Math.cos(tilt)), 0));
        float nx = center.x / center.w, ny = center.y / center.w;
        float unit = CARD_SCALE * Math.min((paired ? 1.80f : 1.58f) / cardWidth, 0.82f / cardHeight);
        float sx = width * 0.5f / center.w * unit, sy = -height * 0.5f / center.w * unit;
        float xx = (right.x - nx * right.w) * sx, xy = (right.y - ny * right.w) * sy;
        float yx = (down.x - nx * down.w) * sx, yy = (down.y - ny * down.w) * sy;
        float wx = right.w * unit / center.w, wy = down.w * unit / center.w;
        // On the reverse side keep the contents readable. Limit foreshortening only at grazing angles.
        float minimum = 0.35f * Math.max(Math.abs(xx), Math.abs(yy));
        if (minimum < 0.001f) return false;
        // Ease through edge-on instead of reversing the perspective gradient in one frame.
        float horizontalSign = Math.clamp(xx / minimum, -1, 1);
        float verticalSign = Math.clamp(yy / minimum, -1, 1);
        xy *= horizontalSign; wx *= horizontalSign;
        yx *= verticalSign; wy *= verticalSign;
        xx = Math.max(Math.abs(xx), minimum); yy = Math.max(Math.abs(yy), minimum);
        xy = Math.clamp(xy, -xx * 0.75f, xx * 0.75f);
        yx = Math.clamp(yx, -yy * 0.75f, yy * 0.75f);
        // Keep the whole card in front of the near plane when the player leans over the hinge.
        float depthRange = (Math.abs(wx) * cardWidth + Math.abs(wy) * cardHeight) * 0.5f;
        if (depthRange > 0.65f) { wx *= 0.65f / depthRange; wy *= 0.65f / depthRange; }
        float cx = (1 + nx) * width / 2, cy = (1 - ny) * height / 2;
        plane.set(xx + cx * wx, xy + cy * wx, wx, yx + cx * wy, yy + cy * wy, wy, cx, cy, 1);
        plane.m20 -= (plane.m00 * cardWidth + plane.m10 * cardHeight) / 2;
        plane.m21 -= (plane.m01 * cardWidth + plane.m11 * cardHeight) / 2;
        plane.m22 -= (wx * cardWidth + wy * cardHeight) / 2;
        plane.invert(inverse);
        return true;
    }

    // GUI glyphs and item sprites accept an affine pose. Use the local derivative at each sprite centre.
    Matrix3x2f tangentAt(float x, float y) {
        float w = plane.m02 * x + plane.m12 * y + plane.m22;
        float px = (plane.m00 * x + plane.m10 * y + plane.m20) / w;
        float py = (plane.m01 * x + plane.m11 * y + plane.m21) / w;
        float xx = (plane.m00 - px * plane.m02) / w, xy = (plane.m01 - py * plane.m02) / w;
        float yx = (plane.m10 - px * plane.m12) / w, yy = (plane.m11 - py * plane.m12) / w;
        return tangent.set(xx, xy, yx, yy, px - xx * x - yx * y, py - xy * x - yy * y);
    }

    Vector2f local(double x, double y) {
        double w = inverse.m02 * x + inverse.m12 * y + inverse.m22;
        return new Vector2f((float) ((inverse.m00 * x + inverse.m10 * y + inverse.m20) / w),
            (float) ((inverse.m01 * x + inverse.m11 * y + inverse.m21) / w));
    }
}
