#!/usr/bin/env python3
"""
Writes a DSD64 stereo DSF file: a 441 Hz tone through a second-order sigma-delta modulator.

    make_dsf.py <output.dsf> [seconds]

No encoder in FFmpeg writes DSD, so this one is made here. Plain Python, no dependencies.
"""

import math
import struct
import sys

SAMPLE_RATE = 2_822_400  # DSD64
TONE_HZ = 441  # A whole number of samples per period: one period is computed once.
AMPLITUDE = 0.5  # Half scale: a second-order modulator stays stable well below full scale.
BLOCK_SIZE = 4096  # Bytes per channel per block, as the DSF spec fixes it.
CHANNELS = 2


def modulate(sample_count):
    """1-bit samples packed LSB first, as DSF stores them."""
    period = SAMPLE_RATE // TONE_HZ
    tone = [AMPLITUDE * math.sin(2 * math.pi * i / period) for i in range(period)]
    out = bytearray((sample_count + 7) // 8)
    integrator1 = integrator2 = 0.0
    feedback = -1.0
    byte = 0
    for i in range(sample_count):
        integrator1 += tone[i % period] - feedback
        integrator2 += integrator1 - feedback
        if integrator2 >= 0:
            feedback = 1.0
            byte |= 1 << (i & 7)
        else:
            feedback = -1.0
        if i & 7 == 7:
            out[i >> 3] = byte
            byte = 0
    if sample_count & 7:
        out[-1] = byte
    return bytes(out)


def main():
    path = sys.argv[1]
    seconds = float(sys.argv[2]) if len(sys.argv) > 2 else 3.0
    sample_count = int(SAMPLE_RATE * seconds)
    channel = modulate(sample_count)

    # Each channel padded to whole blocks with DSD silence (0x69), then the blocks interleaved.
    block_count = (len(channel) + BLOCK_SIZE - 1) // BLOCK_SIZE
    channel = channel.ljust(block_count * BLOCK_SIZE, b"\x69")
    data = bytearray()
    for block in range(block_count):
        chunk = channel[block * BLOCK_SIZE:(block + 1) * BLOCK_SIZE]
        for _ in range(CHANNELS):
            data += chunk

    dsd_chunk_size = 28
    fmt_chunk_size = 52
    data_chunk_size = 12 + len(data)
    file_size = dsd_chunk_size + fmt_chunk_size + data_chunk_size
    with open(path, "wb") as out:
        out.write(b"DSD " + struct.pack("<QQQ", dsd_chunk_size, file_size, 0))
        out.write(b"fmt " + struct.pack(
            "<QIIIIIIQII",
            fmt_chunk_size,
            1,  # format version
            0,  # DSD raw
            2,  # channel type: stereo
            CHANNELS,
            SAMPLE_RATE,
            1,  # bits per sample: LSB first
            sample_count,
            BLOCK_SIZE,
            0,
        ))
        out.write(b"data" + struct.pack("<Q", data_chunk_size))
        out.write(data)


if __name__ == "__main__":
    main()
