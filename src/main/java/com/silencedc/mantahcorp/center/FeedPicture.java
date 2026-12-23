package com.silencedc.mantahcorp.center;

import net.minecraft.world.level.material.MapColor;

/**
 * How a camera picture is packed: one byte per dot. The upper six bits are Minecraft's map color of a block, or
 * one of the numbers it leaves free, and the lower two are the light.
 */
public final class FeedPicture {
    public static final int WIDTH = 144;
    public static final int HEIGHT = 81;

    public static final int DINOSAUR = 1;
    public static final int UNIT = 2;
    public static final int PERSON = 3;
    public static final int OTHER = 4;

    /** Color 0 stands for nothing, so its four lights are free for what is no block. */
    public static final int SKY = 0;
    /** Haze, where the camera sees no farther. */
    public static final int FAR = 1;
    private static final int NOBODY = 2;
    /** Minecraft uses the numbers up to 61. Two are left, each with three lights. */
    private static final int FIRST_FREE = 62;

    private static final int[] SHADES = {150, 200, 240};

    public static int block(int mapColor, int light) {
        return mapColor << 2 | light;
    }

    public static int creature(int code, int light) {
        // Dinosaurs and units get their own color. People and animals share the last light of both.
        return switch (code) {
            case DINOSAUR -> FIRST_FREE << 2 | light;
            case UNIT -> FIRST_FREE + 1 << 2 | light;
            case PERSON -> FIRST_FREE << 2 | 3;
            default -> FIRST_FREE + 1 << 2 | 3;
        };
    }

    /** True if a dot is part of a dinosaur. */
    public static boolean isDinosaur(int dot) {
        return (dot & 0xFF) >> 2 == FIRST_FREE && (dot & 3) != 3;
    }

    /** Red in front, without transparency. */
    public static int color(int dot) {
        int packed = dot & 0xFF;
        int light = packed & 3;
        int base = switch (packed >> 2) {
            case 0 -> packed == SKY ? 0x7FA6C8 : packed == FAR ? 0x6E8596 : NOBODY;
            case FIRST_FREE -> light == 3 ? 0x58E08A : 0xFF7A3C;
            case FIRST_FREE + 1 -> light == 3 ? 0xE8E2C0 : 0x4FD8FF;
            default -> MapColor.byId(packed >> 2).col;
        };
        int shade = packed >> 2 == 0 ? 255 : light == 3 ? 220 : SHADES[light];
        return 0xFF000000 | (base >> 16 & 255) * shade / 255 << 16 | (base >> 8 & 255) * shade / 255 << 8 | (base & 255) * shade / 255;
    }

    private FeedPicture() {}
}
