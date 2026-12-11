"""Fail-closed compatibility stubs for exteraGram reflection helpers."""
from base_plugin import PluginError


def get_field(*args, **kwargs):
    raise PluginError("Java reflection hooks are not supported by HypoGram")


def get_method(*args, **kwargs):
    raise PluginError("Java reflection hooks are not supported by HypoGram")
