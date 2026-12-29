"""Check visible subtitle intervals and the extra audio deliverable in locally generated fixtures."""
from pathlib import Path
import subprocess
import sys
import array

folder = Path(sys.argv[1]).resolve()

def decoded(*args):
    return subprocess.check_output(['ffmpeg', '-nostdin', '-v', 'error', *args, '-'], timeout=45)

for second, visible in [(0.1, False), (1.2, True), (2.4, False), (3.1, True), (5.0, True), (6.5, False)]:
    frame = decoded('-ss', str(second), '-i', str(folder/'landscape.mp4'), '-frames:v', '1',
                    '-vf', 'crop=720:155:280:500,format=gray', '-f', 'rawvideo')
    assert len(frame) == 720*155
    bright = sum(p > 235 for p in frame)
    print(second, 'bright pixels in subtitle area', bright)
    assert (bright > 500) == visible

def audio(name):
    stream = decoded('-i', str(folder/name), '-vn', '-ac', '1', '-ar', '16000', '-f', 's16le')
    levels = array.array('h', stream)
    if sys.byteorder == 'big':
        levels.byteswap()
    rms = (sum(level * level for level in levels) / len(levels)) ** .5
    assert rms > 100
    print(name, 'mono samples at 16 kHz', len(levels), 'RMS', round(rms, 1))
    return stream

assert audio('portrait.mp4') == audio('mix.m4a')
audio('square.mp4')
audio('quarter.mp4')
print('PASS captions and audio')

