"""Data-only descriptors for common exteraGram settings imports."""
from dataclasses import dataclass


@dataclass
class Header:
    text: str


@dataclass
class Text:
    text: str
    subtext: str = ""
    icon: str = ""


@dataclass
class Input:
    key: str
    text: str
    default: str = ""
    subtext: str = ""
    icon: str = ""


@dataclass
class Switch:
    key: str
    text: str
    default: bool = False
    subtext: str = ""
    icon: str = ""
