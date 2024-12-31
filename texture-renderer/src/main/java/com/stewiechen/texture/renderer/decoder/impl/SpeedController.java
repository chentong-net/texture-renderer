package com.stewiechen.texture.renderer.decoder.impl;

import android.util.Log;

class SpeedController {

    private static final String TAG = "SpeedController";
    private static final long ONE_MILLION = 1000000L;

    private long prePtsUs = 0;
    private long preMonoUs = 0;
    private long fixedFrameDurationUs = 0;
    private boolean loopReset = true;

    public void setFixedPlaybackRate(int fps) {
        if (fps <= 0) {
            return;
        }
        fixedFrameDurationUs = ONE_MILLION / fps;
    }

    public void sync(long presentationTimeUs) {
        if (preMonoUs == 0) {
            preMonoUs = System.nanoTime() / 1000;
            prePtsUs = presentationTimeUs;
        } else {
            long frameDelta;
            if (loopReset) {
                prePtsUs = presentationTimeUs - ONE_MILLION / 30;
                loopReset = false;
            }

            if (fixedFrameDurationUs != 0) {
                frameDelta = fixedFrameDurationUs;
            } else {
                frameDelta = presentationTimeUs - prePtsUs;
            }

            if (frameDelta < 0) {
                frameDelta = 0;
            } else if (frameDelta > 10 * ONE_MILLION) {
                frameDelta = 5 * ONE_MILLION;
            }

            long desiredUs = preMonoUs + frameDelta;
            long nowUs = System.nanoTime() / 1000;

            while (nowUs < desiredUs - 100) {
                long sleepTimeUs = desiredUs - nowUs;
                if (sleepTimeUs > 500000) {
                    sleepTimeUs = 500000;
                }
                try {
                    Thread.sleep(sleepTimeUs / 1000, (int) (sleepTimeUs % 1000) * 1000);
                } catch (InterruptedException e) {
                    Log.e(TAG, e.getMessage(), e);
                }
                nowUs = System.nanoTime() / 1000;
            }

            preMonoUs += frameDelta;
            prePtsUs += frameDelta;
        }
    }

    public void reset() {
        prePtsUs = 0;
        preMonoUs = 0;
    }
}
