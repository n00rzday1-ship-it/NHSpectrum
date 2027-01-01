// Local-only UI smoke test. No USB access or firmware write.
const { chromium } = require("playwright-core");
const assert = require("node:assert/strict");
const path = require("node:path");
const {pathToFileURL} = require("node:url");
const fs = require("node:fs");
const url = pathToFileURL(path.resolve(process.argv[2] || "docs/index.html")).href;
(async () => {
  const browser = await chromium.launch({ channel: "chrome", headless:true });
  try {
    fs.mkdirSync("renders",{recursive:true});
    for (const desktop of [true,false]) {
      const page = await browser.newPage({colorScheme:desktop?"light":"dark"});
      const errors=[];
      page.on("pageerror",e=>errors.push(e.message));
      await page.addInitScript(supported => {
        const port = {
          open:async ({baudRate})=>{if (baudRate!==115200) throw Error("Wrong baud")},
          readable:new ReadableStream({start(c){
            c.enqueue(new TextEncoder().encode(JSON.stringify({v:1,type:"status",
              chip:"ESP32-WROOM-32",firmware:"huntware-wroom32-1.1.0"})+"\n"))
          }}),
          writable:new WritableStream({write(bytes){
            if (new TextDecoder().decode(bytes)!=="hello\n") throw Error("Unexpected write");
          }}),
          close:async ()=>{document.body.dataset.closed="yes"}
        };
        Object.defineProperty(navigator,"serial",{value:supported ? {
          addEventListener(){}, requestPort:async ()=>port
        }:undefined});
      },desktop);
      await page.goto(url);
      const dark=()=>page.evaluate(()=>document.documentElement.classList.contains("dark"));
      assert.equal(await dark(),!desktop);
      assert.equal(await page.locator("#controls").isVisible(),desktop);
      assert.equal(await page.locator("#desktop").isVisible(),!desktop);
      for (let toggle=0;toggle<2;toggle++) {
        const mode=await dark()?"black":"white";
        for (const width of desktop?[1440,1100,861,768,701]:[700,425,390,360,320]) {
          await page.setViewportSize({width,height:960});
          const bad=await page.evaluate(()=>{
            const nodes=[document.documentElement,...document.querySelectorAll("button,.copy,.workspace,.brand,.specs div,nav,footer")];
            return nodes.filter(n=>n.scrollWidth>n.clientWidth+1 && n.clientWidth)
              .map(n=>n.id || n.className || n.tagName);
          });
          if (width===1440 || width===390 || bad.length)
            await page.screenshot({path:"renders/"+mode+"-"+width+".png",fullPage:true});
          console.log(mode,width,bad);
          assert.deepEqual(bad,[]);
        }
        await page.locator("#theme").click();
        assert.notEqual(await dark(),mode==="black");
        await page.reload();
        assert.notEqual(await dark(),mode==="black");
      }
      if (desktop) {
        await page.locator("#check").click();
        await page.locator("#notice.good").waitFor({timeout:5000});
        assert.match(await page.locator("#notice").innerText(),/huntware-wroom32-1\.1\.0/);
        assert.equal(await page.locator("body").getAttribute("data-closed"),"yes");
      }
      assert.deepEqual(errors,[]);
      await page.close();
    }
  } finally { await browser.close(); }
})().catch(error=>{console.error(error);process.exitCode=1});
