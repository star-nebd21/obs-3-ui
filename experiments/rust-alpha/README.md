# Web-source transparency on Android ARM64

Local test on 763145e, Samsung SM-S931B, December 15, 2026. It compares `AndroidRgbaFrame::submitBitmap` processing with experimental implementations. No code from obs-rust was integrated.

From the project root, with ADB connected to a single device, NDK 29.0.14206865, Python 3, and the `aarch64-linux-android` Rust target installed, run:

```powershell
python experiments/rust-alpha/run.py
python experiments/rust-alpha/run.py --neon
python experiments/rust-alpha/run.py --rust-neon
```

The test used rustc 1.100.1 in `out/rust-ab/tool`. Sample CSVs and summaries are written to `out/rust-ab`. Each run extracts the app's C++ code and compiles it with Clang at -O3. Rust uses opt-level 3. The NEON variants process multiple pixels per instruction. The temporary executable is removed from the phone when the test ends.

The test used core 2, with 6 warm-up rounds and 40 comparisons per case, alternating the order. Every image byte was checked, including row padding. Small test dimensions exercise leftover pixels. Inputs are synthetic, and phone load can vary. Firefox, the full compositor, encoding, and energy use were not measured.

## Results at 1080 × 1920

Medians in milliseconds per image. Each row has its own reference measurement.

| Variant | Original C++, simple page | Variant, simple page | Original C++, dual HTML | Variant, dual HTML |
|---|---:|---:|---:|---:|
| Rust | 4,325 | 4,357 | 4,259 | 3,852 |
| C++ NEON | 4,360 | 0,380 | 3,999 | 1,054 |
| Rust NEON | 4,318 | 0,392 | 3,941 | 1,679 |

The simple page discards the background color, while dual HTML reconstructs alpha using two backgrounds. For this operation, it is preferable to test C++ NEON in the app before adding a Rust dependency. The next experiment should measure frame time, resource usage, and temperature across equivalent sessions with transparent sources active.
