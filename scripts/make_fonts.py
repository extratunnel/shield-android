# SPDX-License-Identifier: AGPL-3.0-only
# SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
"""Copy Inter (SIL OFL 1.1) from an official release into the :insights module's res/font, where the app shares it.

    curl -LO https://github.com/rsms/inter/releases/download/v4.1/Inter-4.1.zip && unzip Inter-4.1.zip -d /tmp/inter
    python3 scripts/make_fonts.py /tmp/inter

The files are copied unchanged; only the names change, because Android resource names must be lower case. The OFL
text goes to src/main/assets/licenses/Inter-OFL.txt so it ships inside the app.
"""
import shutil
import sys
from pathlib import Path

MODULE = Path(__file__).resolve().parents[1] / "insights" / "src" / "main"
WEIGHTS = {400: "Inter-Regular.ttf", 500: "Inter-Medium.ttf", 600: "Inter-SemiBold.ttf"}


def main() -> None:
    release = Path(sys.argv[1] if len(sys.argv) > 1 else "/tmp/inter")
    (MODULE / "res" / "font").mkdir(parents=True, exist_ok=True)
    for weight, name in WEIGHTS.items():
        out = MODULE / "res" / "font" / f"insights_inter_{weight}.ttf"
        shutil.copyfile(release / "extras" / "ttf" / name, out)
        print(out.name, out.stat().st_size, "bytes")
    (MODULE / "assets" / "licenses").mkdir(parents=True, exist_ok=True)
    shutil.copyfile(release / "LICENSE.txt", MODULE / "assets" / "licenses" / "Inter-OFL.txt")


if __name__ == "__main__":
    main()
