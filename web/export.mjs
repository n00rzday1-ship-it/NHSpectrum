// Build a self-contained GitHub Pages and desktop version of the USB installer.
// Run from the repository root after tools/build_web_assets.sh.
import { readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import assert from "node:assert/strict";

const web = fileURLToPath(new URL("./public/", import.meta.url));
const assets = process.env.WEB_ASSETS || "web-assets";
const data = (base, name, type) =>
  "data:" + type + ";base64," + readFileSync(join(base, name)).toString("base64");
const source = (base,name) => readFileSync(join(base,name), "utf8");
let html = source(web,"index.html");
function embed(tag, replacement) {
  assert.ok(html.includes(tag), "Missing source reference: " + tag);
  html = html.replaceAll(tag, () => replacement);
}
embed('href="logo.png"', 'href="' + data(web,"logo.png","image/png") + '"');
embed('src="logo.png"', 'src="' + data(web,"logo.png","image/png") + '"');
embed('src="devkit.svg"', 'src="' + data(web,"devkit.svg","image/svg+xml") + '"');
embed('href="THIRD_PARTY.txt"', 'download="THIRD_PARTY.txt" href="' +
  data(assets,"THIRD_PARTY.txt","text/plain") + '"');
embed('<link rel="stylesheet" href="style.css">', '<style>\n'+source(web,"style.css")+'\n</style>');
let javascript = "";
for (const [base,name] of [[assets,"serial.js"],[assets,"firmware.js"],[web,"device.js"],[web,"ui.js"]]) {
  const code = source(base,name);
  assert.doesNotMatch(code, /<\/script/i);
  embed('<script src="' + name + '" defer></script>', "");
  javascript += "<script>\n" + code + "\n</script>\n";
}
embed("</body>", javascript + "</body>");
assert.doesNotMatch(html, /chatgpt\.site|<script src=|src="(?!data:)/i);
writeFileSync(process.argv[2] || "docs/index.html", html);

