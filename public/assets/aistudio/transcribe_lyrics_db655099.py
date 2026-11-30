# Word-level lyric timestamps for choreography (faster-whisper).
# Usage: python -I scripts/transcribe_lyrics.py assets/edit.wav [small|medium]
# Install: pip install faster-whisper
import sys
from faster_whisper import WhisperModel
m = WhisperModel(sys.argv[2] if len(sys.argv)>2 else "small", device="cpu", compute_type="int8")
segs, info = m.transcribe(sys.argv[1], word_timestamps=True, vad_filter=False, beam_size=5)
print("lang", info.language, info.language_probability)
for s in segs:
    print(f"[{s.start:6.2f}-{s.end:6.2f}] {s.text}")
    print("   ", " ".join(f"{w.word.strip()}@{w.start:.2f}-{w.end:.2f}" for w in s.words))
