"""Build both HUNTWARE packages locally for the desktop web flasher."""
import pathlib
import subprocess
import zipfile

root = pathlib.Path(__file__).resolve().parents[1]
project = root / "firmware/esp32_nhspectrum_wroom32"
out = root / "build/desktop-packages"
out.mkdir(exist_ok=True, parents=True)
checks = out / "activity-test"
subprocess.run(["g++", "-std=c++11", "-Wall", "-Wextra", "-Werror", "-fsanitize=undefined",
                "-fno-sanitize-recover=all", str(project / "test/activity.cpp"), "-o", str(checks)], check=True)
subprocess.run([str(checks)], check=True)
print("Passive activity tests passed")
for size, target in [(2, "esp32wroom32_2mb"), (4, "phone4")]:
    subprocess.run(["pio", "run", "-d", str(project), "-e", target], check=True)
    folder = project / ".pio/build" / target
    package = out / f"huntware-{size}.zip"
    with zipfile.ZipFile(package, "w", zipfile.ZIP_DEFLATED) as archive:
        for name in ("bootloader.bin", "partitions.bin", "firmware.bin"):
            data = (folder / name).read_bytes()
            if name == "partitions.bin":
                assert 32 <= len(data) <= 4096 and data[:2].hex() == "aa50"
                assert any(data[i+2:i+4] == bytes(2) and int.from_bytes(data[i+4:i+8], "little") == 65536
                           for i in range(0, len(data), 32))
            else:
                assert data[0] == 233 and data[12:14] == bytes(2)
                assert (1 << (data[3] >> 4)) == size
                assert 24 <= len(data) <= (0x7000 if name == "bootloader.bin" else size * 1048576 - 65536)
            if name == "firmware.bin":
                assert b"huntware-wroom32-1.1.0" in data and b"radio_window" in data
            archive.write(folder / name, name)
    print("Bundled", package.name, package.stat().st_size)
