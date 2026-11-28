"""Validate the shipped audio, not just the offline synthesis functions."""
import math
import struct
import unittest
import wave

import generate_sfx as synth


class PackagedSoundTest(unittest.TestCase):
    def test_wavs_match_source_and_are_safe_for_playback(self):
        for name, (duration, peak, _) in synth.SOUNDS.items():
            with self.subTest(name=name):
                path = synth.OUT / ('sfx_' + name + '.wav')
                with wave.open(str(path), 'rb') as wav:
                    self.assertEqual((wav.getnchannels(), wav.getsampwidth(), wav.getframerate()),
                                     (1, 2, synth.RATE))
                    self.assertEqual(wav.getnframes(), round(duration * synth.RATE))
                    self.assertEqual(wav.getcomptype(), 'NONE')
                    data = wav.readframes(wav.getnframes())
                actual = struct.unpack('<%dh' % (len(data) // 2), data)
                expected = synth.samples(name)
                # Allow a one-LSB difference between platform math libraries.
                self.assertLessEqual(max(abs(a - b) for a, b in zip(actual, expected)), 1)
                self.assertEqual(actual[0], 0)
                self.assertEqual(actual[-1], 0)
                self.assertGreater(max(actual), 1000)
                self.assertLess(min(actual), -1000)
                self.assertLessEqual(max(abs(a) for a in actual), round(peak * 32767) + 1)

    def test_interface_click_is_softer_than_combat(self):
        def rms(name):
            data = synth.samples(name)
            return math.sqrt(sum(x * x for x in data) / len(data))
        self.assertLess(rms('click'), rms('hit') * .6)
        self.assertLess(rms('click'), rms('ko') * .6)


if __name__ == '__main__':
    unittest.main()
