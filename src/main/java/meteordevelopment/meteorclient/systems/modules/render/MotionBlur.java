package meteordevelopment.meteorclient.systems.modules.render;

import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;

public final class MotionBlur extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    public final Setting<Mode> mode = sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("mode").description("Classic blends recent frames for PvP-style trails. Velocity blurs along motion vectors.")
        .defaultValue(Mode.Classic).build());

    public final Setting<Double> strength = sgGeneral.add(new DoubleSetting.Builder()
        .name("strength").description("Classic trail persistence or Velocity exposure strength. UI always stays clear.")
        .defaultValue(0.65).range(0, 1).sliderRange(0, 1).build());

    public final Setting<Quality> quality = sgGeneral.add(new EnumSetting.Builder<Quality>()
        .name("quality").description("Number of samples along each motion vector.")
        .defaultValue(Quality.Medium).visible(() -> mode.get() == Mode.Velocity).build());

    public final Setting<Boolean> hands = sgGeneral.add(new BoolSetting.Builder()
        .name("hands").description("Include first-person arms and held items in motion blur.")
        .defaultValue(true).build());

    public MotionBlur() {
        super(Categories.Render, "motion-blur",
            "Camera and first-person motion blur without blurring UI. Suspended while an Iris shader pack is active.", "motionblur");
    }

    public enum Mode { Classic, Velocity }

    public enum Quality {
        Low(8), Medium(12), High(20);

        public final int samples;

        Quality(int samples) {
            this.samples = samples;
        }
    }
}
