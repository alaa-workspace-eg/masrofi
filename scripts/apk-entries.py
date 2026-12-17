#!/usr/bin/env python3
"""Every entry inside an APK outside META-INF, one per line: crc size name.

Used to compare the APK a CI run proved on the device with the APK that gets signed and handed
over. Same lines on both sides means the same code and the same resources; only the signature
block differs, and a signature changes nothing that runs.
"""
import sys
import zipfile


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: apk-entries.py path/to/app.apk")
        return 2
    with zipfile.ZipFile(sys.argv[1]) as z:
        for info in sorted(z.infolist(), key=lambda i: i.filename):
            if info.filename.startswith("META-INF/"):
                continue
            print("%08x %d %s" % (info.CRC, info.file_size, info.filename))
    return 0


if __name__ == "__main__":
    sys.exit(main())
