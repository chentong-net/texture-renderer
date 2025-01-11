package com.stewiechen.texture.renderer.impl.yuv;

class YUVShader {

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

    // RGB coefficients
    public static final float[] YUV_MATRIX = {
            1f, 1f, 1f,
            0f, -0.344136f, 1.772f,
            1.402f, -0.714136f, 0f
    };

    // YUV offset
    public static final float[] YUV_OFFSET = {
            0f, -0.50196078431f, -0.50196078431f
    };

    public static final String VERTEX_SHADER = """
            attribute vec4 vPosition;
            attribute vec4 vTexCoordinate;
            varying vec2 v_TexCoordinate;
            void main() {
                v_TexCoordinate = vec2(vTexCoordinate.x, vTexCoordinate.y);
                gl_Position = vPosition;
            }
            """;

    public static final String FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D sampler_y;
            uniform sampler2D sampler_u;
            uniform sampler2D sampler_v;
            varying vec2 v_TexCoordinate;
            uniform mat3 convertMatrix;
            uniform vec3 offset;
            uniform float alpha;
            void main() {
                highp vec3 yuvColor;
                highp vec3 rgbColor;
                yuvColor.x = texture2D(sampler_y, v_TexCoordinate).r;
                yuvColor.y = texture2D(sampler_u, v_TexCoordinate).r;
                yuvColor.z = texture2D(sampler_v, v_TexCoordinate).r;
                yuvColor += offset;
                rgbColor = convertMatrix * yuvColor;
                gl_FragColor=vec4(rgbColor, alpha);
            }
            """;
}
