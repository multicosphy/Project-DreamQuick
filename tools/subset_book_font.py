"""Prepare the offline display face from Google Fonts' Noto Serif SC variable TTF."""
import hashlib
from pathlib import Path
import sys
from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

# https://github.com/google/fonts/tree/main/ofl/notoserifsc
source = Path(sys.argv[1])
if hashlib.sha256(source.read_bytes()).hexdigest() != '050080d9255a86808f2945BFFAC582B31EF32BC36411CE29563B4961670C66F9'.lower():
    raise ValueError("Unexpected source. Review the font and its license first.")
font = TTFont(source, recalcTimestamp=False)
instantiateVariableFont(font, {"wght": 550}, inplace=True)
chars = set(range(0x20, 0x250)) | set(range(0x2000, 0x2070)) | set(range(0x3000, 0x3040)) | set(range(0xFF01, 0xFF61))
for high in range(0xb0, 0xf8):
    for low in range(0xa1, 0xff):
        chars.update(map(ord, bytes([high, low]).decode("gb2312", errors="ignore")))
sub = subset.Subsetter()
sub.populate(unicodes=chars)
sub.subset(font)
names = {1:"Lake Serif",2:"Regular",3:"DreamQuick Lake Serif 1",4:"Lake Serif Regular",6:"LakeSerif-Regular",16:"Lake Serif",17:"Regular"}
for name in font["name"].names:
    if name.nameID in names:
        name.string = names[name.nameID].encode(name.getEncoding())
out = Path(__file__).resolve().parents[1] / "core/ui/src/main/res/font/lake_serif.ttf"
out.parent.mkdir(parents=True, exist_ok=True)
font.save(out)
print(out, out.stat().st_size, len(TTFont(out).getBestCmap()))
