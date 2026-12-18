<!-- SPDX-License-Identifier: CC-BY-4.0 -->
<!-- SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi) -->
# Third-party material in :insights

## Natural Earth (public domain)
`src/main/assets/world110m.txt` is derived from Natural Earth 1:110m Cultural Vectors,
Admin 0 – Countries (naturalearthdata.com, via github.com/nvkelso/natural-earth-vector).
Natural Earth is in the public domain. We simplified the outlines (Douglas–Peucker, 0.25°),
dropped Antarctica, and sampled a 2° dot grid per country for the dot-matrix map.
Made with Natural Earth. Free vector and raster map data @ naturalearthdata.com.

## Flags: flag-icons (MIT)
`src/main/res/drawable-nodpi/insights_flag_*.png` are rasterised from the 1x1 SVGs of
flag-icons by Panayiotis Lipiridis (github.com/lipis/flag-icons), as copied into
`site/assets/flags`, and clipped to circles at draw time.

The MIT License (MIT)
Copyright (c) 2013 Panayiotis Lipiridis

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and
associated documentation files (the "Software"), to deal in the Software without restriction,
including without limitation the rights to use, copy, modify, merge, publish, distribute,
sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or
substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT
NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES
OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN
CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## Inter (SIL Open Font License 1.1)
`src/main/res/font/insights_inter_{400,500,600}.ttf` are Inter Regular, Medium and SemiBold from the official
Inter 4.1 release (github.com/rsms/inter, `extras/ttf/`), unmodified apart from the file names Android needs.
The app module uses the same three files. Copyright (c) 2016 The Inter Project Authors. The licence text is in
`src/main/assets/licenses/Inter-OFL.txt` (it ships inside the app) and in the fonts' own name tables.
`scripts/make_fonts.py` re-copies them from a downloaded release.
