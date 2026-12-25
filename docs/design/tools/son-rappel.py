"""Génère le son des rappels de prise : deux accords de piano électrique, le second tenu (ticket #105).

    python3 docs/design/tools/son-rappel.py    # écrit app/src/main/res/raw/rappel_prise.wav

Après un changement de son, changer aussi l'identifiant du canal dans RappelsPrises : Android ne change plus le son d'un
canal déjà créé.
"""
import math
import pathlib
import struct
import wave

FREQUENCE = 44100
DUREE = 2.2
TOUR = 2 * math.pi
# (instant en secondes, notes en Hz)
ACCORDS = [(0, (196, 293.7, 349.2, 440)), (.38, (174.6, 261.6, 329.6, 523.3))]
SORTIE = pathlib.Path(__file__).parents[3] / "app/src/main/res/raw/rappel_prise.wav"


def note(f, x):
    """Piano électrique : une porteuse modulée par elle-même, une attaque brillante, un léger trémolo."""
    enveloppe = .7 * min(1, x / .005) * math.exp(-2.3 * x) * (1 + .25 * math.sin(TOUR * 5 * x))
    timbre = 1.6 * math.exp(-5 * x) * math.sin(TOUR * f * x) + .35 * math.exp(-14 * x) * math.sin(TOUR * f * 7 * x)
    return enveloppe * math.sin(TOUR * f * x + timbre)


son = [0.0] * int(FREQUENCE * DUREE)
for debut, notes in ACCORDS:
    i0 = int(debut * FREQUENCE)
    for f in notes:
        for i in range(i0, len(son)):
            son[i] += note(f, (i - i0) / FREQUENCE)
fondu = int(.1 * FREQUENCE)
for k in range(fondu):
    son[-1 - k] *= k / fondu
crete = max(map(abs, son))
SORTIE.parent.mkdir(parents=True, exist_ok=True)
with wave.open(str(SORTIE), "wb") as w:
    w.setnchannels(1)
    w.setsampwidth(2)
    w.setframerate(FREQUENCE)
    w.writeframes(b"".join(struct.pack("<h", int(x / crete * .8 * 32767)) for x in son))
