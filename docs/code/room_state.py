"""Decode native state records independently of the editor. See rom/data_format.md."""
from struct import unpack_from


def read_state_data(rom, pc):
    if pc < 0 or pc + 26 > len(rom):
        raise ValueError(f"Truncated room state at {pc}")
    words = unpack_from("<10H", rom, pc + 6)
    return {
        "level_data": int.from_bytes(rom[pc:pc + 3], "little"),
        "tileset": rom[pc + 3],
        "music_data": rom[pc + 4],
        "music_track": rom[pc + 5],
        **dict(zip(("fx_ptr", "enemy_set", "enemy_gfx", "bg_scroll", "scrolls",
                    "special", "main_asm", "plm_set_ptr", "bg_data", "setup_asm"), words)),
    }
