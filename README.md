## texture-renderer

**纹理渲染器**

### 说明

渲染OES纹理到指定Surface

*Vertex Shder*

```glsl
attribute vec4 vPosition;
attribute vec4 vTexCoordinateRgb;
varying vec2 v_TexCoordinateRgb;
void main() {
    v_TexCoordinateRgb = vec2(vTexCoordinateRgb.x, vTexCoordinateRgb.y);
    gl_Position = vPosition;
}
```

*Fragment Shader*

```glsl
#extension GL_OES_EGL_image_external : require
precision mediump float;
uniform samplerExternalOES texture;
varying vec2 v_TexCoordinateRgb;
void main () {
    vec4 rgbColor = texture2D(texture, v_TexCoordinateRgb);
    gl_FragColor = vec4(rgbColor.r, rgbColor.g, rgbColor.b, rgbColor.r);
}
```

*顶点坐标*

```java
public static final float[] VERTEX_COORDINATE = new float[]{
    -1f, 1f,
    -1f, -1f,
    1f, 1f,
    1f, -1f,
};
```

*纹理坐标*

```java
/**
 * 纹理坐标
 */
public static final float[] TEXTURE_COORDINATE = new float[]{
    0f, 0f,
    0f, 1f,
    1f, 0f,
    1f, 1f,
};
```

### 使用方法

1. 创建`Renderer`

```java
IRenderer renderer = new OESRenderer();
```

2. 创建Decoder

*TextureView*

```java
// 保证SurfaceTexture成功创建
@Override
public void onSurfaceTextureAvailable(@NonNull SurfaceTexture surfaceTexture, int width, int height) {
    Decoder decoder = new HwDecoder(new Surface(surfaceTexture), renderer);
}
```

*SurfaceView*

```java
// 保证Surface成功创建
@Override
public void surfaceCreated(@NonNull SurfaceHolder holder) {
    Decoder decoder = new HwDecoder(holder.getSurface(), renderer);
}
```

3. 添加回调

```java
decoder.setDecoderListener(new IDecoderListener() {

    // 开始解码
    @Override
    public void onStart(int width, int height) {}

    // 解码
    @Override
    public void onDecode(long frameIndex) {}

    // 渲染
    @Override
    public void onRender() {}

    // 解码完成
    @Override
    public void onComplete() {}

    // 销毁
    @Override
    public void onDestroy() {}

    // 异常回调
    @Override
    public void onFailed(int errCode, String errMsg) {}
});
```

4. 设置循环播放

```java
decoder.setLoop(isLoop);
```

5. 是否循环播放

```java
decoder.isLoop();
```

6. 开始

```java
decoder.start();
```

7. 更新Viewport

```java
decoder.updateViewPort(width, height);
```

> 当Surface**大小发生改变**时（如：`onSurfaceTextureSizeChanged`、`surfaceChanged`），应当调用此方法

8. 停止

```java
decoder.stop();
```
