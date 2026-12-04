/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.systems.modules.render;

import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;

/** Settings only: the world render hook also runs while the effect fades out. */
public class NightMode extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgColor = settings.createGroup("Advanced Color", false);
    private final SettingGroup sgFog = settings.createGroup("Advanced Fog", false);

    public final Setting<Double> strength = sgGeneral.add(new DoubleSetting.Builder()
        .name("strength").description("Overall night grading and fog strength.")
        .defaultValue(0.65).range(0, 1).sliderRange(0, 1).build());

    public final Setting<Double> hue = sgGeneral.add(new DoubleSetting.Builder()
        .name("hue").description("Cold blue at 0, violet at 1.")
        .defaultValue(0.3).range(0, 1).sliderRange(0, 1).build());

    public final Setting<Boolean> fog = sgGeneral.add(new BoolSetting.Builder()
        .name("atmosphere-fog")
        .description("Uneven distant fog in the Overworld. Disabled by No Render fog or an active Iris shader pack.")
        .defaultValue(true).build());

    public final Setting<Double> exposure = sgColor.add(new DoubleSetting.Builder()
        .name("exposure").description("Exposure adjustment in stops before the overall strength is applied.")
        .defaultValue(-1.15).range(-3, 0).sliderRange(-3, 0).build());

    public final Setting<Double> tint = sgColor.add(new DoubleSetting.Builder()
        .name("tint").description("Blue-violet tint in shadows and midtones; bright warm colors are protected.")
        .defaultValue(0.45).range(0, 1).sliderRange(0, 1).build());

    public final Setting<Double> skyDarkness = sgColor.add(new DoubleSetting.Builder()
        .name("sky-darkness").description("Additional sky darkening. Unavailable with an active Iris shader pack.")
        .defaultValue(0.35).range(0, 1).sliderRange(0, 1).build());

    public final Setting<Double> fogDensity = sgFog.add(new DoubleSetting.Builder()
        .name("density").description("Distance fog density; distant silhouettes remain visible.")
        .defaultValue(1).range(0, 2).sliderRange(0, 2).visible(fog::get).build());

    public final Setting<Double> fogStart = sgFog.add(new DoubleSetting.Builder()
        .name("start-distance").description("Fog starts at this fraction of the effective render distance.")
        .defaultValue(0.25).range(0, 0.75).sliderRange(0, 0.75).visible(fog::get).build());

    public final Setting<Double> fogVariation = sgFog.add(new DoubleSetting.Builder()
        .name("variation").description("Natural changes in fog thickness. Zero gives uniform distance fog.")
        .defaultValue(0.65).range(0, 1).sliderRange(0, 1).visible(fog::get).build());

    public final Setting<Double> fogSpeed = sgFog.add(new DoubleSetting.Builder()
        .name("flow-speed").description("Slow world-space drift in blocks per second. Zero freezes the fog.")
        .defaultValue(0.6).range(0, 3).sliderRange(0, 3).visible(fog::get).build());

    public NightMode() {
        super(Categories.Render, "night-mode", "Cool blue-violet night grading with soft, uneven distant fog.", "nightmode");
    }
}
