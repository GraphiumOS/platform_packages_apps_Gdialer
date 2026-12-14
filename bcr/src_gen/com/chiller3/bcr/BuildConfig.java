// BCR's BuildConfig for the copy of BCR's recording engine in Gdialer (see ../../../../README).
// It runs in com.graphium.dialer, so the IDs and the provider authority are Gdialer's: they
// must not clash with the BCR app (com.chiller3.bcr), which is installed too.
package com.chiller3.bcr;

public final class BuildConfig {
    public static final boolean DEBUG = false;
    public static final String APPLICATION_ID = "com.graphium.dialer";
    public static final String BUILD_TYPE = "release";
    public static final int VERSION_CODE = 133133;
    public static final String VERSION_NAME = "2.8.r13.g2aaeb3b (Gdialer)";
    public static final String PROJECT_URL_AT_COMMIT =
            "https://github.com/chenxiaolong/BCR/tree/2aaeb3b7012b022aab0f41913256efd9e40136e6";
    public static final String PROVIDER_AUTHORITY = "com.graphium.dialer.bcr.provider";
}
