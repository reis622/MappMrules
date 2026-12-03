package com.notifyguard.app.shizuku;

interface IShellService {
    void destroy() = 16777114;
    String exec(String cmd) = 1;
    String applyChannelMode(String pkg, int uid, int mode) = 2;
    String restoreChannels(String pkg, int uid, String backupJson) = 3;
    int myUid() = 4;
}
