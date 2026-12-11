package org.telegram.messenger.plugins;

/**
 * Stable Java entry point for app-to-plugin events.
 * Payloads are JSON strings so the public API does not expose Telegram internals.
 */
public final class HypoGramHookManager {

    public static final String EVENT_APP_INITIALIZED = "app.initialized";

    private HypoGramHookManager() {
    }

    public static void dispatchEvent(String eventName, String jsonPayload) {
        if (eventName == null || !eventName.matches("[a-z][a-z0-9_.-]{0,63}")) {
            return;
        }
        try {
            HypoGramPythonRuntime.dispatchEvent(eventName, jsonPayload);
        } catch (Throwable error) {
            // Plugin callbacks must never crash the Telegram process.
            org.telegram.messenger.FileLog.e(error);
        }
    }
}
