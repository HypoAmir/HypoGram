"""Small safe subset of exteraGram android_utils imports."""
import logging


def log(message):
    logging.getLogger("HypoGramPlugin").info("%s", message)


def run_on_ui_thread(callback):
    raise RuntimeError("UI thread callbacks are not exposed in the current HypoGram SDK")


def copy_to_clipboard(text):
    raise RuntimeError("Clipboard access requires an explicit HypoGram capability")
