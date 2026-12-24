package com.studio.shizutools.shizuku;

interface IOpenAppShellService {
    // Required transaction code for Shizuku v13+ UserService process destroy on unbind
    void destroy() = 16777114;

    int setPackageEnabled(String packageName, boolean enabled) = 1;
    int forceStopPackage(String packageName) = 2;
    String readRecentsDump() = 3;
}
