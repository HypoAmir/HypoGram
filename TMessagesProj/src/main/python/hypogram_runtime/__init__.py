"""HypoGram's bundled Python plugin runtime bootstrap."""

RUNTIME_VERSION = "1.0.0"
PLUGIN_API_VERSION = 1


def runtime_info():
    """Return a stable runtime self-check payload for the Java bridge."""
    return "HypoGram Python runtime " + RUNTIME_VERSION + " (Plugin API " + str(PLUGIN_API_VERSION) + ")"
