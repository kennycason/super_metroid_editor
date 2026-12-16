import unittest

from room_state import read_state_data


class RoomStateTest(unittest.TestCase):
    def test_unaligned_record_and_distinct_adjacent_fields(self):
        state = read_state_data(b"pad" + bytes(range(26)), 3)
        self.assertEqual(0x020100, state["level_data"])
        self.assertEqual(3, state["tileset"])
        self.assertEqual((4, 5), (state["music_data"], state["music_track"]))
        self.assertEqual(0x0706, state["fx_ptr"])
        self.assertEqual(0x1514, state["plm_set_ptr"])
        self.assertEqual(0x1918, state["setup_asm"])

    def test_truncated_record_is_rejected(self):
        for offset in (-1, 1):
            with self.assertRaises(ValueError):
                read_state_data(bytes(26), offset)
