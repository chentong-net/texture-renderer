package com.stewiechen.texture.renderer.impl.oes;

class OESShader {

    /**
     * 顶点坐标
     */
    public static final float[] VERTEX_COORDINATE = new float[]{
            -1f, 1f,
            -1f, -1f,
            1f, 1f,
            1f, -1f,
    };

    /**
     * 纹理坐标
     */
    public static final float[] TEXTURE_COORDINATE = new float[]{
            0f, 0f,
            0f, 1f,
            1f, 0f,
            1f, 1f,
    };

    public static final String VERTEX_SHADER = """
            attribute vec4 vPosition;
            attribute vec4 vTexCoordinateRgb;
            varying vec2 v_TexCoordinateRgb;
            void main() {
                v_TexCoordinateRgb = vec2(vTexCoordinateRgb.x, vTexCoordinateRgb.y);
                gl_Position = vPosition;
            }
            """;

    public static final String FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES texture;
            uniform float alpha;
            varying vec2 v_TexCoordinateRgb;
            void main () {
                vec4 rgbColor = texture2D(texture, v_TexCoordinateRgb);
                gl_FragColor = vec4(rgbColor.r, rgbColor.g, rgbColor.b, alpha);
            }
            """;
}
