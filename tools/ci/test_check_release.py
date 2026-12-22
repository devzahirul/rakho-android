import struct
import unittest

import check_release as C


def dex(classes_and_fields, table=0x50):
    """A minimal dex: only the header offsets, strings, types and fields that dex_fields reads."""
    strings = sorted({s for pair in classes_and_fields for s in pair})
    types = sorted({c for c, _ in classes_and_fields})
    o_str = 0x70
    o_type = o_str + 4 * len(strings)
    o_field = o_type + 4 * len(types)
    at = o_field + 8 * len(classes_and_fields)
    offsets, blob = [], b""
    for s in strings:
        offsets.append(at + len(blob))
        blob += bytes([len(s)]) + s.encode() + b"\0"
    header = bytearray(o_str)
    struct.pack_into("<8I", header, 0x38, len(strings), o_str, len(types), o_type, 0, 0, 0, 0)
    struct.pack_into("<2I", header, table, len(classes_and_fields), o_field)
    fields = b"".join(struct.pack("<HHI", types.index(c), 0, strings.index(f)) for c, f in classes_and_fields)
    return bytes(header) + struct.pack(f"<{len(strings)}I", *offsets) + struct.pack(f"<{len(types)}I", *(strings.index(t) for t in types)) + fields + blob


class CheckReleaseTest(unittest.TestCase):
    def test_fields_are_read_with_their_class(self):
        self.assertEqual(C.dex_fields(dex([("La;", "peer"), ("Lb;", "x")])), {"La;->peer", "Lb;->x"})

    def test_a_class_without_a_constructor_is_noticed(self):
        data = dex([("La;", "<init>"), ("Lb;", "getComponents")], table=0x58)
        self.assertEqual(C.dex_constructors(data), {"La;"})

    def test_a_renamed_field_is_missing_even_if_its_name_is_used_elsewhere(self):
        fields = C.dex_fields(dex([("Lcom/sun/jna/Pointer;", "m"), ("Lother;", "peer")]))
        self.assertIn("Lcom/sun/jna/Pointer;->peer", C.NEEDED_FIELDS - fields)


if __name__ == "__main__":
    unittest.main()
