package com.stewiechen.texture.renderer.common;

public class RGBA {

    public static final RGBA RED = new RGBA(255.0f, 0.0f, 0.0f, 0.0f);

    public static final RGBA BLACK = new RGBA(0.0f, 0.0f, 0.0f, 0.0f);

    public float r;

    public float g;

    public float b;

    public float a;

    public RGBA(float r, float g, float b, float a) {
        this.r = r;
        this.g = g;
        this.b = b;
        this.a = a;
    }
}
