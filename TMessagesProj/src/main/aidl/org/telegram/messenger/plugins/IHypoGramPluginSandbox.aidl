package org.telegram.messenger.plugins;

import android.os.ParcelFileDescriptor;

interface IHypoGramPluginSandbox {
    String getRuntimeInfo();
    void loadPlugin(String pluginId, String entrypoint, in ParcelFileDescriptor archive, in String[] grantedPermissions);
    void unloadPlugin(String pluginId);
    void dispatchEvent(String eventName, String jsonPayload);
}
