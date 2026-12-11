"""Fail-closed compatibility module for Telegram client APIs."""
from base_plugin import PluginError


def __getattr__(name):
    raise PluginError("Telegram client API is not yet available in HypoGram: " + name)
