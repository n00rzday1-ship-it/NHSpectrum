const {test} = require("node:test");
const assert = require("node:assert/strict");
const {createHash} = require("node:crypto");
const {inflateSync} = require("node:zlib");
const fs = require("node:fs");
const path = require("node:path");
const {runInThisContext} = require("node:vm");
const {detect} = require("../public/device.js");
const folder = path.resolve(process.env.WEB_ASSETS || "web-assets");
global.window = {};
require(path.join(folder,"firmware.js"));
runInThisContext(fs.readFileSync(path.join(folder,"serial.js"),"utf8"));
const packages = window.HUNTWARE;
const connected = () => true;
function fake(id=0x1640ef) {
  return {
    chip:{CHIP_NAME:"ESP32", BOOTLOADER_FLASH_OFFSET:4096}, writes:0,
    async detectChip(mode){ this.mode=mode; },
    async readReg(){return 0;},
    async runStub(){this.IS_STUB=true;},
    async readFlashId(){return id;},
    async writeFlash(){this.writes++;}
  };
}
for (const size of [2,4]) test(size+" MiB real Espressif writer on simulated flash", async () => {
  const driver = new Espressif.ESPLoader({transport:{getInfo:()=>""},baudrate:115200,
    terminal:{clean(){},writeLine(){},write(){}}});
  const device = fake(size===2 ? 0x1540ef : 0x1640ef);
  delete device.writeFlash;
  Object.assign(driver,device);
  let chunks = [], verified=0, pct=0;
  const offsets=[4096,32768,65536];
  driver.flashDeflBegin = async (_,__,address) => {
    assert.equal(address, offsets[verified]);
    chunks=[];
  };
  driver.flashDeflBlock = async (block,i) => { assert.equal(chunks.length,i); chunks.push(block); };
  driver.flashDeflFinish = async reboot => assert.equal(reboot,false);
  driver.flashMd5sum = async (address, length) => {
    assert.equal(address,offsets[verified]);
    const expected = Buffer.from(Object.values(packages[size])[verified++].data,"base64");
    const bytes = inflateSync(Buffer.concat(chunks));
    assert.deepEqual(bytes.subarray(0,expected.length),expected);
    assert.equal(length,bytes.length);
    return createHash("md5").update(bytes).digest("hex");
  };
  const board = await detect(driver, size===2, packages);
  assert.equal(driver.mode,size===2?"no_reset":"default_reset");
  assert.equal(board.size,size);
  assert.equal(verified,0);
  await assert.rejects(board.install(false,connected),/confirm/);
  await board.install(true,connected,(_,p) => {assert.ok(p>=pct && p<=100); pct=p;});
  assert.equal(pct,100);
  assert.equal(verified,3);
  await assert.rejects(board.install(true,connected),/confirm/);
});
test("rejects unknown chips, protection and unsupported capacities before writing",async()=>{
  for(const device of [fake(0x1740ef), fake(0x160000), {...fake(),chip:{CHIP_NAME:"ESP32-S3"}},
    {...fake(),secureDownloadMode:true}, {...fake(),readReg:async ()=>0x100000},
    {...fake(),readReg:async ()=>0x10}]) {
    await assert.rejects(detect(device,false,packages));
    assert.equal(device.writes,0);
  }
});
test("wrong partition table with a valid checksum is blocked",async()=>{
  const bad = structuredClone(packages);
  bad[2]["partitions.bin"] = bad[4]["partitions.bin"];
  await assert.rejects(detect(fake(0x1540ef),true,bad),/partition/);
});
test("corrupted image fails the package check",async()=>{
  const bad = structuredClone(packages);
  bad[4]["firmware.bin"].data="AA==";
  await assert.rejects(detect(fake(),false,bad),/SHA-256/);
});
test("chip replacement or disconnect invalidates review",async()=>{
  for(const disconnected of [true,false]){
    const device = fake();
    const board = await detect(device,false,packages);
    if(!disconnected) device.readFlashId=async()=>0x1640ab;
    await assert.rejects(board.install(true,()=>!disconnected), /changed|confirm/);
    assert.equal(device.writes,0);
  }
});
test("failure during install never reports 100% or retries",async()=>{
  const device=fake();
  const board=await detect(device,false,packages);
  device.writeFlash=async opts=>{
    assert.equal(opts.eraseAll,false);
    opts.reportProgress(2,954928,954928);
    throw Error("verification failed");
  };
  let last;
  await assert.rejects(board.install(true,connected,(_,p)=>last=p),/verification failed/);
  assert.ok(last<100);
  await assert.rejects(board.install(true,connected),/confirm/);
});

const {checkRunning} = require("../public/device.js");
function serialPeer(chunks) {
  return {
    closed:false, writes:[],
    async open(config) { assert.equal(config.baudRate,115200); },
    readable:new ReadableStream({start(controller) {
      for (const chunk of chunks) controller.enqueue(new TextEncoder().encode(chunk));
    }}),
    get writable() { return this.stream ??= new WritableStream({
      write: bytes => { this.writes.push(new TextDecoder().decode(bytes)); }
    }); },
    async close() {
      assert.equal(this.readable.locked,false);
      assert.equal(this.writable.locked,false);
      this.closed=true;
    }
  };
}
test("running firmware check recognizes the original hello and the new periodic status",async () => {
  for (const type of ["hello_ack","status"]) {
    const fw = "huntware-wroom32-1.0." + (type==="status" ? 1 : 0);
    const line = JSON.stringify({v:1,type,firmware:fw,chip:"ESP32-WROOM-32"});
    const p = serialPeer(["ets Jul 29\n",line.slice(0,33),line.slice(33),"\r\n"]);
    assert.equal(await checkRunning(p,300),fw);
    assert.deepEqual(p.writes,["hello\n"]);
    assert.equal(p.closed,true);
  }
});
test("1.1.0 status can identify the companion alongside activity messages", async () => {
  const peer = serialPeer([
    JSON.stringify({v:1,type:"radio_window",source:"ble",flags:1}) + "\n",
    JSON.stringify({v:1,type:"status",phase:"BLE",ble_ready:true,chip:"ESP32-WROOM-32",
      firmware:"huntware-wroom32-1.1.0"}) + "\n"
  ]);
  assert.equal(await checkRunning(peer,300),"huntware-wroom32-1.1.0");
  assert.deepEqual(peer.writes,["hello\n"]);
  assert.ok(peer.closed);
});
test("an anonymous status, unknown board or incomplete response never confirms a boot",async () => {
  const p = serialPeer(['{"v":1,"type":"status"}\n','{"v":1,"type":"hello_ack","chip":"other"}\n','{"v":1']);
  await assert.rejects(checkRunning(p,50),/No HUNTWARE identity/);
  assert.equal(p.closed,true);
});
test("download mode gives restart guidance and releases serial",async () => {
  const p = serialPeer(["waiting for download\n"]);
  await assert.rejects(checkRunning(p,100),/tap EN/);
  assert.equal(p.closed,true);
});

test("a phone without Web Serial can copy the fixed site link, including manual fallback",async () => {
  const html = fs.readFileSync(path.join(__dirname,"../public/index.html"),"utf8");
  const nodes = Object.fromEntries(Array.from(html.matchAll(/ id="([^"]+)"/g), m=>[m[1],{
    hidden:false, textContent:"", children:[], setAttribute(k,v){this[k]=v}, querySelector(){return {setAttribute(){}}}, append(){ }
  }]));
  nodes.desktopUrl.textContent = html.match(/id="desktopUrl">([^<]+)</)[1];
  let copied;
  const context = {window:{isSecureContext:true, addEventListener(){}},
    navigator:{clipboard:{async writeText(text){copied = text}}},
    document:{documentElement:{classList:{toggle(){},contains(){return false}}}, querySelector(){return {}},
      createElement(){return {append(){}}}, createTextNode(){return {}}, getElementById(id){return nodes[id]}}};
  require("node:vm").runInNewContext(fs.readFileSync(path.join(__dirname,"../public/ui.js"),"utf8"),context);
  assert.equal(nodes.theme["aria-label"],"Use black theme");
  nodes.theme.onclick();
  assert.equal(nodes.theme["aria-label"],"Use white theme");
  assert.match(nodes.notice.textContent,/1\.1\.0/);
  assert.equal(nodes.controls.hidden,true);
  assert.equal(nodes.health.hidden,true);
  assert.equal(nodes.desktop.hidden,false);
  assert.match(nodes.description.textContent,/desktop Chrome or Edge/);
  await nodes.copySite.onclick();
  assert.equal(copied,"https://n00rzday1-ship-it.github.io/NHSpectrum/");
  delete context.navigator.clipboard;
  await nodes.copySite.onclick();
  assert.match(nodes.notice.textContent,/Select the address/);
});

test("all controls and SVG symbols have unique IDs", () => {
  const html = fs.readFileSync(path.join(__dirname,"../public/index.html"),"utf8");
  const identifiers = Array.from(html.matchAll(/ id="([^"]+)"/g), m => m[1]);
  assert.equal(identifiers.length,new Set(identifiers).size);
  for (const [,ref] of html.matchAll(/<use href="#([^"]+)"/g)) {
    assert.ok(html.includes('<symbol id="'+ref+'"'));
  }
  assert.match(html, /<button id="copy">/);
});
