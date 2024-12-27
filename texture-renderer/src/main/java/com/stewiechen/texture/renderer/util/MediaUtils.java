package com.stewiechen.texture.renderer.util;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.util.Log;

import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;

public class MediaUtils {

    private static final String TAG = "MediaUtils";

    private static boolean isTypeMapInit = false;
    private static final HashMap<String, Boolean> supportTypeMap = new HashMap<>();

    public static final String MIME_HEVC = "video/hevc";

    public static MediaExtractor getExtractor(String path) {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(path);
            return extractor;
        } catch (IOException e) {
            Log.e(TAG, "path error: " + e.getMessage(), e);
            return null;
        }
    }

    /**
     * 是否为 h265 的视频
     */
    public static boolean checkIsHevc(MediaFormat videoFormat) {
        String mime = videoFormat.getString(MediaFormat.KEY_MIME);
        return mime != null && mime.contains("hevc");
    }

    public static int getVideoTrack(MediaExtractor extractor) {
        int numTracks = extractor.getTrackCount();
        for (int i = 0; i < numTracks; i++) {
            MediaFormat format = extractor.getTrackFormat(i);
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("video/")) {
                Log.i(TAG, "extractor selected track " + i + " (" + mime + "): " + format);
                return i;
            }
        }
        return -1;
    }

    public static int selectAudioTrack(MediaExtractor extractor) {
        int numTracks = extractor.getTrackCount();
        for (int i = 0; i < numTracks; i++) {
            MediaFormat format = extractor.getTrackFormat(i);
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) {
                Log.i(TAG, "Extractor selected track " + i + " (" + mime + "): " + format);
                return i;
            }
        }
        return -1;
    }

    /**
     * 检查设备解码支持类型
     */
    public synchronized static boolean checkSupportCodec(String mimeType) {
        if (!isTypeMapInit) {
            isTypeMapInit = true;
            getSupportType();
        }
        return supportTypeMap.containsKey(mimeType.toLowerCase(Locale.ROOT));
    }

    private static void getSupportType() {
        try {
            MediaCodecList codecList = new MediaCodecList(MediaCodecList.ALL_CODECS);
            for (MediaCodecInfo codecInfo : codecList.getCodecInfos()) {
                if (codecInfo.isEncoder()) {
                    continue;
                }
                String[] types = codecInfo.getSupportedTypes();
                for (String type : types) {
                    supportTypeMap.put(type.toLowerCase(Locale.ROOT), true);
                }
            }
            Log.i(TAG, "supportType=" + supportTypeMap.keySet());
        } catch (Throwable t) {
            Log.e(TAG, "getSupportType " + t);
        }
    }
}

