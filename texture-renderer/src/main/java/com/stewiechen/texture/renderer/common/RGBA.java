package com.stewiechen.texture.renderer.common;

public record RGBA(float r, float g, float b, float a) {
    public static final RGBA RED = new RGBA(255.0f, 0.0f, 0.0f, 1.0f);

    public static final RGBA BLACK = new RGBA(0.0f, 0.0f, 0.0f, 1.0f);
}
