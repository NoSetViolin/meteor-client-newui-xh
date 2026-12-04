/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.systems.modules.render;

import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;

/** Settings only: the world render hook also runs while the effect fades out. */
public class NightMode extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgColor = settings.createGroup("Advanced Color", false);
    private final SettingGroup sgFog = settings.createGroup("Advanced Fog", false);
    private final SettingGroup sgAurora = settings.createGroup("Aurora Sky", false);
    private final SettingGroup sgHands = settings.createGroup("Held Item Effects", false);

    public enum Mode { Aurora, Classic }
    public final Setting<Mode> mode = sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("mode").description("Aurora replaces the sky and colors skylight; Classic uses the original screen grading.")
        .defaultValue(Mode.Aurora).build());
    public final Setting<Boolean> sky = sgAurora.add(new BoolSetting.Builder().name("custom-sky")
        .description("Pink sky with NeoRaven-style animated aurora curtains. Overworld only; unavailable with Iris shader packs.")
        .defaultValue(true).build());
    public final Setting<SettingColor> skyColor = sgAurora.add(new ColorSetting.Builder().name("sky-color")
        .description("Base sky color.").defaultValue(new SettingColor(170, 122, 151)).build());
    public final Setting<SettingColor> auroraColor = sgAurora.add(new ColorSetting.Builder().name("aurora-color")
        .description("Aurora and held-item primary color.").defaultValue(new SettingColor(255, 128, 199)).build());
    public final Setting<SettingColor> auroraSecondary = sgAurora.add(new ColorSetting.Builder().name("second-color")
        .description("Upper curtains and held-item secondary color.").defaultValue(new SettingColor(228, 194, 255)).build());
    public final Setting<Double> auroraBrightness = sgAurora.add(new DoubleSetting.Builder().name("aurora-brightness")
        .description("Brightness of the curtains.").defaultValue(1).range(0, 2).sliderRange(0, 2).build());
    public final Setting<Double> auroraSpeed = sgAurora.add(new DoubleSetting.Builder().name("aurora-speed")
        .description("Continuous curtain animation speed.").defaultValue(1).range(0, 3).sliderRange(0, 3).build());
    public final Setting<Double> skyLight = sgAurora.add(new DoubleSetting.Builder().name("skylight-tint")
        .description("Colors skylight while retaining block-light tint and cave darkness. Zero disables it.")
        .defaultValue(0.3).range(0, 1).sliderRange(0, 1).build());
    public final Setting<Double> auroraExposure = sgAurora.add(new DoubleSetting.Builder().name("aurora-exposure")
        .description("Exposure for Aurora mode, independent of Classic settings.")
        .defaultValue(0).range(-2, 1).sliderRange(-2, 1).build());
    public final Setting<Boolean> handGlow = sgHands.add(new BoolSetting.Builder().name("item-glow")
        .description("Thin item contours and a full-surface fracture network with flowing light; preserves the underlying texture.")
        .defaultValue(true).build());
    public final Setting<Double> glowStrength = sgHands.add(new DoubleSetting.Builder().name("glow-strength")
        .description("Thin item contour opacity.").defaultValue(0.75).range(0, 1).sliderRange(0, 1).build());
    public final Setting<Double> crackDensity = sgHands.add(new DoubleSetting.Builder().name("crack-density")
        .description("Density of the full-surface thin crack network. Zero keeps only the thin contour.")
        .defaultValue(1.5).range(0, 3).sliderRange(0, 3).visible(handGlow::get).build());
    public final Setting<Boolean> swordWisps = sgHands.add(new BoolSetting.Builder().name("sword-wisps")
        .description("Three smoothly drifting lights and tapered trails around each held sword.")
        .defaultValue(true).build());
    public final Setting<Double> trailLifetime = sgHands.add(new DoubleSetting.Builder().name("trail-lifetime")
        .description("Sword light trail lifetime in seconds.").defaultValue(0.35).range(0.05, 1).sliderRange(0.05, 1).build());

    public final Setting<Double> strength = sgGeneral.add(new DoubleSetting.Builder()
        .name("strength").description("Overall atmosphere, fog and held-item effect strength.")
        .defaultValue(0.65).range(0, 1).sliderRange(0, 1).build());

    public final Setting<Double> hue = sgGeneral.add(new DoubleSetting.Builder()
        .name("hue").description("Cold blue at 0, violet at 1.")
        .defaultValue(0.3).range(0, 1).sliderRange(0, 1).visible(() -> mode.get() == Mode.Classic).build());

    public final Setting<Boolean> fog = sgGeneral.add(new BoolSetting.Builder()
        .name("atmosphere-fog")
        .description("Dense, uneven white fog in the Overworld. Disabled by No Render fog or an active Iris shader pack.")
        .defaultValue(true).build());

    public final Setting<Double> exposure = sgColor.add(new DoubleSetting.Builder()
        .name("exposure").description("Exposure adjustment in stops before the overall strength is applied.")
        .defaultValue(-1.15).range(-3, 0).sliderRange(-3, 0).visible(() -> mode.get() == Mode.Classic).build());

    public final Setting<Double> tint = sgColor.add(new DoubleSetting.Builder()
        .name("tint").description("Blue-violet tint in shadows and midtones; bright warm colors are protected.")
        .defaultValue(0.45).range(0, 1).sliderRange(0, 1).visible(() -> mode.get() == Mode.Classic).build());

    public final Setting<Double> skyDarkness = sgColor.add(new DoubleSetting.Builder()
        .name("sky-darkness").description("Additional sky darkening. Unavailable with an active Iris shader pack.")
        .defaultValue(0.35).range(0, 1).sliderRange(0, 1).visible(() -> mode.get() == Mode.Classic).build());

    public final Setting<Double> fogDensity = sgFog.add(new DoubleSetting.Builder()
        .name("density").description("Distance fog density; distant silhouettes remain visible.")
        .defaultValue(1.6).range(0, 4).sliderRange(0, 4).visible(fog::get).build());

    public final Setting<Double> fogDistance = sgFog.add(new DoubleSetting.Builder()
        .name("distance").description("Fog range in blocks, limited by the effective render distance. Independent of high view-distance settings.")
        .defaultValue(160).range(32, 512).sliderRange(32, 256).visible(fog::get).build());

    public final Setting<Double> fogStart = sgFog.add(new DoubleSetting.Builder()
        .name("start-distance").description("Fog-free near distance as a fraction of the fog range.")
        .defaultValue(0.15).range(0, 0.75).sliderRange(0, 0.75).visible(fog::get).build());

    public final Setting<Double> fogVariation = sgFog.add(new DoubleSetting.Builder()
        .name("variation").description("Natural changes in fog thickness. Zero gives uniform distance fog.")
        .defaultValue(0.65).range(0, 1).sliderRange(0, 1).visible(fog::get).build());

    public final Setting<Double> fogSpeed = sgFog.add(new DoubleSetting.Builder()
        .name("flow-speed").description("Slow world-space drift in blocks per second. Zero freezes the fog.")
        .defaultValue(0.6).range(0, 3).sliderRange(0, 3).visible(fog::get).build());

    public NightMode() {
        super(Categories.Render, "night-mode", "Pink aurora, colored skylight, dense white fog and flowing held-item effects.", "nightmode");
    }
}
