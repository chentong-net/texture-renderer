package com.stewiechen.texture.renderer.common;

import android.util.Log;

public class Logger {

    public static void i(String tag, String msg, Object... args) {
        Log.i(tag, String.format(msg, args));
    }

    public static void d(String tag, String msg, Object... args) {
        Log.d(tag, String.format(msg, args));
    }

    public static void w(String tag, String msg, Object... args) {
        Log.d(tag, String.format(msg, args));
    }

    public static void e(String tag, Throwable throwable, String msg, Object... args) {
        Log.e(tag, String.format(msg, args), throwable);
    }
}
