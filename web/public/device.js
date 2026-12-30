"use strict";
// Each connection owns one loader. Keep serial traffic local to the browser.
const Flasher = (() => {
  const layout = [
    ["bootloader.bin", 0x1000, 0x8000],
    ["partitions.bin", 0x8000, 0x9000],
    ["firmware.bin", 0x10000, null]
  ];
  function requireCheck(value, message) {
    if (!value) throw new Error(message);
  }
  async function checkChip(loader) {
    requireCheck(loader.chip?.CHIP_NAME === "ESP32", "This package requires a classic ESP32.");
    requireCheck(!loader.secureDownloadMode, "Secure download mode is unsupported.");
    const flags = await loader.readReg(0x3ff5a000);
    const boot = await loader.readReg(0x3ff5a018);
    requireCheck(Number.isInteger(flags) && Number.isInteger(boot) &&
      !(flags & 0x07f00000) && !(boot & 0x30),
      "Flash protection or unreadable security flags. Use the board manufacturer's updater.");
  }
  async function identify(loader) {
    const id = (await loader.readFlashId()) & 0xffffff;
    requireCheck(id === ((await loader.readFlashId()) & 0xffffff), "Flash ID changed. Check USB power.");
    const size = ({21: 2, 22: 4})[id >>> 16];
    requireCheck(size && (id & 255) > 0 && (id & 255) < 255,
      "Unable to confirm a 2 or 4 MiB flash chip. Check power and board type.");
    return {id, size};
  }
  async function images(size, packages) {
    const files = [];
    for (const [name,address,limit] of layout) {
      const entry = packages?.[size]?.[name];
      requireCheck(entry, "Firmware missing. Download a fresh flasher.");
      const data = Uint8Array.from(atob(entry.data), ch => ch.charCodeAt(0));
      const hash = new Uint8Array(await crypto.subtle.digest("SHA-256",data));
      requireCheck(Array.from(hash, x => x.toString(16).padStart(2,"0")).join("") === entry.sha256,
        name + " failed SHA-256 verification. Get a fresh flasher.");
      const partition = name === "partitions.bin";
      const valid = partition ? data[0] === 0xaa && data[1] === 0x50 :
        data[0] === 0xe9 && !data[12] && !data[13] && (1 << (data[3] >> 4)) === size;
      requireCheck(valid && data.length >= 32 && address + data.length <= (limit || size * 1048576),
        name + " is incompatible with this flash layout.");
      files.push({address,data});
    }
    const table = new DataView(files[1].data.buffer);
    let end = 0x9000, fits = false;
    requireCheck(table.byteLength % 32 === 0, "Invalid partition table length.");
    for (let i=0; i<table.byteLength; i+=32) {
      const magic = table.getUint16(i,true);
      if (magic === 0xffff || magic === 0xebeb) break;
      const address = table.getUint32(i+4,true);
      const length = table.getUint32(i+8,true);
      requireCheck(magic === 0x50aa && address >= end && address % 4096 === 0 &&
        length > 0 && length % 4096 === 0 && address + length <= size * 1048576,
        "Incompatible or overlapping flash partition.");
      if (address === files[2].address && table.getUint16(i+2,true) === 0)
        fits = length >= files[2].data.length;
      end = address + length;
    }
    requireCheck(fits, "Application does not fit the factory partition.");
    return files;
  }
  async function detect(loader, manual, packages) {
    await loader.detectChip(manual ? "no_reset" : "default_reset", manual ? 2 : 3);
    await checkChip(loader);
    await loader.runStub();
    requireCheck(loader.IS_STUB, "Could not start the temporary RAM helper.");
    const {id, size} = await identify(loader);
    const files = await images(size, packages);
    let consumed = false;
    return {
      size, id,
      info: files.map(({data,address},i) => ({name:layout[i][0],bytes:data.length,address})),
      async install(approved, current, progress) {
        requireCheck(approved && !consumed && current(), "Check the board and confirm installation first.");
        consumed = true;
        await checkChip(loader);
        requireCheck((await identify(loader)).id === id && current(), "Board changed. Connect again.");
        const lengths = files.map(x => Math.ceil(x.data.length/4)*4);
        const total = lengths.reduce((a,b) => a+b,0);
        await loader.writeFlash({
          fileArray:files, flashMode:"keep", flashFreq:"keep", flashSize:"keep",
          eraseAll:false, compress:true,
          reportProgress(i,written,bytes) {
            requireCheck(current(),"Board disconnected.");
            const done = lengths.slice(0,i).reduce((a,b) => a+b,0) + written;
            progress((written >= bytes ? "Verifying " : "Writing ") + layout[i][0],
              Math.min(99, Math.floor(done * 100 / total)));
          }
        });
        // The pinned Espressif stub checks an MD5 read from flash for every image.
        requireCheck(current(),"USB connection lost. Verification incomplete.");
        progress("Checksums verified",100);
      }
    };
  }
  return {detect};
})();
if (typeof module !== "undefined") module.exports = Flasher;
