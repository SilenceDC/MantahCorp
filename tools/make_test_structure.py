"""Writes the empty rooms with a stone floor that every GameTest runs in."""
import gzip
import struct
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/gametest/resources/data/mantahcorp_tests/structure"
END, INT, STRING, LIST, COMPOUND = 0, 3, 8, 9, 10


def text(value):
    raw = value.encode()
    return struct.pack(">H", len(raw)) + raw


def tag(kind, name, payload):
    return bytes([kind]) + text(name) + payload


def items(kind, payloads):
    return bytes([kind]) + struct.pack(">i", len(payloads)) + b"".join(payloads)


def integer(value):
    return struct.pack(">i", value)


END_TAG = bytes([END])


def room(name, width, height, depth):
    blocks = [
        tag(LIST, "pos", items(INT, [integer(x), integer(0), integer(z)])) + tag(INT, "state", integer(0)) + END_TAG
        for x in range(width) for z in range(depth)
    ]
    root = (
        tag(INT, "DataVersion", integer(3955))
        + tag(LIST, "size", items(INT, [integer(width), integer(height), integer(depth)]))
        + tag(LIST, "palette", items(COMPOUND, [tag(STRING, "Name", text("minecraft:stone")) + END_TAG]))
        + tag(LIST, "blocks", items(COMPOUND, blocks))
        + tag(LIST, "entities", items(END, []))
        + END_TAG
    )
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / f"{name}.nbt").write_bytes(gzip.compress(tag(COMPOUND, "", root), mtime=0))


room("empty", 16, 8, 16)
room("hall", 40, 18, 40)
room("site", 70, 26, 42)
room("field", 80, 26, 80)
