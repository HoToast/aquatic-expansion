"""Synthesize the original Call of the Deep cue, then encode it as mono Ogg Vorbis."""

import argparse
from pathlib import Path
import subprocess

import numpy as np


def wave():
    rate, duration = 44100, 4.8
    time = np.arange(round(rate * duration)) / rate
    rng = np.random.default_rng(89426)
    spectrum = np.fft.rfft(rng.standard_normal(time.size))
    hz = np.fft.rfftfreq(time.size, 1 / rate)
    spectrum *= (1 - np.exp(-(hz / 38) ** 2)) * np.exp(-(hz / 700) ** 1.45)
    noise = np.fft.irfft(spectrum, time.size)
    noise /= np.std(noise)

    def tone(frequency):
        return np.sin(2 * np.pi * np.cumsum(np.broadcast_to(frequency, time.shape)) / rate)

    def swell(center, width):
        return np.exp(-0.5 * ((time - center) / width) ** 2)

    low = 0.40 * tone(51 + 2 * np.sin(time * 1.24))
    low += 0.24 * tone(73 - 5 * swell(2.4, 1.0)) + 0.17 * tone(101 + 2 * np.sin(time * 0.72))
    answer = swell(1.5, 0.46) * tone(176 + 37 * swell(1.5, 0.6) + 4 * np.sin(time * 17))
    answer += 0.45 * swell(2.7, 0.66) * tone(242 - 70 * swell(3.0, 0.87) + 5 * np.sin(time * 23))
    echo = np.interp(time - 0.29, time, answer, left=0)
    texture = 0.14 * noise * (0.76 + 0.24 * np.sin(time * 8) ** 2)
    envelope = np.sin(np.pi * time / duration) ** 1.4
    signal = np.tanh((0.68 * low + 0.31 * answer + 0.11 * echo + texture) * envelope)
    signal *= 0.36 / np.max(np.abs(signal))
    return rate, (signal * 32767).astype("<i2").tobytes()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ffmpeg", default="ffmpeg")
    args = parser.parse_args()
    output = Path(__file__).resolve().parents[2] / "src/main/resources/assets/aquatic_expansion/sounds/events/call_of_the_deep.ogg"
    output.parent.mkdir(parents=True, exist_ok=True)
    rate, pcm = wave()
    subprocess.run([args.ffmpeg, "-v", "error", "-y", "-f", "s16le", "-ar", str(rate), "-ac", "1",
                    "-i", "pipe:0", "-c:a", "libvorbis", "-q:a", "5", str(output)], input=pcm, check=True)
