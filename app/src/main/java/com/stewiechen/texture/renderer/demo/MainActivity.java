package com.stewiechen.texture.renderer.demo;

import android.content.Intent;
import android.database.Cursor;
import android.graphics.SurfaceTexture;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Surface;
import android.view.TextureView;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.constraintlayout.widget.ConstraintLayout;

import com.stewiechen.ffmpeg.codec.FFmpegDecoder;
import com.stewiechen.texture.renderer.decoder.Decoder;
import com.stewiechen.texture.renderer.decoder.IDecoderListener;
import com.stewiechen.texture.renderer.decoder.impl.HwDecoder;
import com.stewiechen.texture.renderer.impl.OESRenderer;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";

    private static final int REQUEST_VIDEO_PICK = 1;

    private boolean isInit = false;

    private Decoder decoder;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        TextureView textureView = (TextureView) findViewById(R.id.videoView);
        textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(@NonNull SurfaceTexture surface, int width, int height) {
                isInit = true;
            }

            @Override
            public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture surface, int width, int height) {
                if (decoder != null) {
                    decoder.updateViewPort(width, height);
                }
            }

            @Override
            public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture surface) {
                if (decoder != null) {
                    decoder.destroy();
                }
                return false;
            }

            @Override
            public void onSurfaceTextureUpdated(@NonNull SurfaceTexture surface) {

            }
        });
        Button button = findViewById(R.id.openGalleryToPickVideo);
        button.setOnClickListener((view) -> {
            if (isInit) {
                if (decoder != null) {
                    decoder.stop();
                    decoder.destroy();
                }
                runOnUiThread(this::openGalleryToPickVideo);
            }
        });
    }

    private void openGalleryToPickVideo() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
        intent.setType("video/*");
        startActivityForResult(intent, REQUEST_VIDEO_PICK);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_VIDEO_PICK && resultCode == RESULT_OK && data != null) {
            Uri selectedVideoUri = data.getData();
            if (selectedVideoUri != null) {
                String videoPath = getRealPathFromURI(selectedVideoUri);
                if (videoPath != null) {
                    TextureView textureView = findViewById(R.id.videoView);
                    decoder = new FFmpegDecoder(new Surface(textureView.getSurfaceTexture()), new OESRenderer());
                    decoder.setDecoderListener(new IDecoderListener() {
                        @Override
                        public void onStart(int width, int height) {
                            ConstraintLayout.LayoutParams params = (ConstraintLayout.LayoutParams) textureView.getLayoutParams();
                            if (width > 0 && height > 0) {
                                params.dimensionRatio = width + ":" + height;
                            } else {
                                params.dimensionRatio = "16:9";
                            }
                            textureView.setLayoutParams(params);
                        }
                    });
                    decoder.start(videoPath);
                } else {
                    Toast.makeText(this, "无法获取视频路径", Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    private String getRealPathFromURI(Uri contentUri) {
        String[] projection = {MediaStore.Video.Media.DATA};
        Cursor cursor = getContentResolver().query(contentUri, projection, null, null, null);
        if (cursor != null) {
            int columnIndex = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATA);
            cursor.moveToFirst();
            String path = cursor.getString(columnIndex);
            cursor.close();
            return path;
        }
        return null;
    }
}