"use strict";
const el = id => document.getElementById(id);
const description = el("description").textContent;
let link = null, writing = false;
const serialAvailable = !!(window.isSecureContext && navigator.serial && crypto.subtle);
const usable = serialAvailable && window.Espressif && window.HUNTWARE;

function theme(light,save=false) {
  document.documentElement.classList.toggle("dark", !light);
  document.querySelector('meta[name="theme-color"]').content = light ? "#ffffff" : "#000000";
  el("theme").querySelector("use").setAttribute("href", light ? "#moon" : "#sun");
  el("theme").title = light ? "Use black theme" : "Use white theme";
  el("theme").setAttribute("aria-label",el("theme").title);
  if (save) {
    try { localStorage.setItem("light",String(light)); } catch {}
  }
}
theme(!document.documentElement.classList.contains("dark"));
el("theme").onclick = () => theme(document.documentElement.classList.contains("dark"),true);
function log(text,kind="") {
  const row = document.createElement("div");
  const time = document.createElement("time");
  time.textContent = new Date().toTimeString().slice(0,8);
  row.append(time, document.createTextNode(text));
  row.className = kind;
  const box = el("log");
  if (box.childElementCount >= 150) box.firstElementChild.remove();
  box.append(row);
  box.scrollTop = box.scrollHeight;
}
el("copy").onclick = async () => {
  const button = el("copy").querySelector("span");
  try {
    await navigator.clipboard.writeText(Array.from(el("log").children,
      row => row.firstChild.textContent+"  "+row.lastChild.textContent).join("\n"));
    button.textContent="Copied";
  } catch {
    const range = document.createRange();
    range.selectNodeContents(el("log"));
    const selection = getSelection();
    selection.removeAllRanges();
    selection.addRange(range);
    button.textContent="Log selected";
  }
  setTimeout(() => button.textContent="Copy log",1800);
};
function status(text,kind="") {
  el("status").textContent = text;
  el("status").className = kind;
}
function notice(text,success=false) {
  el("notice").textContent = text;
  el("notice").className = success ? "good" : "";
}
function updateControls(busy) {
  el("check").disabled = busy || !serialAvailable;
  el("connect").disabled = el("manual").disabled = busy || !usable;
  el("connect").querySelector("span").textContent = busy ? "Connecting…" : "Connect ESP32";
  el("manualHelp").hidden = !el("manual").checked || el("controls").hidden;
}
el("manual").onchange = () => updateControls(false);
el("accept").onchange = () => el("install").disabled = !el("accept").checked;
function renderReview(board) {
  el("health").hidden = el("controls").hidden = el("manualHelp").hidden = true;
  el("review").hidden = false;
  el("description").textContent = "Your ESP32 is in download mode. Keep it plugged in. Review the verified HUNTWARE files below.";
  el("accept").checked = false;
  el("install").disabled = true;
  el("size").textContent = board.size + " MiB detected";
  el("details").replaceChildren(...board.info.map(file => {
    const row = document.createElement("div");
    for (const value of [file.name, "0x"+file.address.toString(16), Math.ceil(file.bytes/1024)+" KiB"]) {
      const span = document.createElement("span");
      span.textContent = value;
      row.append(span);
    }
    return row;
  }));
  status("Ready", "live");
  log("Classic ESP32 · " + board.size + " MiB · flash ID 0x"+board.id.toString(16),"success");
  log("Three SHA-256 checks passed. No sectors changed.","success");
}
async function closeLink(s,reset) {
  if (link !== s) return;
  s.closing = true;
  el("review").hidden = el("progress").hidden = true;
  el("description").textContent = description;
  if (reset && !s.lost) {
    try { await s.loader.after("hard_reset",false); }
    catch { log("Tap EN once to restart your board.","error"); }
  }
  try { await s.transport?.disconnect(); }
  catch { log("Reconnect USB before starting a new session.","error"); }
  link = null;
  el("health").hidden = el("controls").hidden = false;
  el("size").textContent = "2 or 4 MiB";
  updateControls(false);
}
async function fail(s,err) {
  if (s !== link || s.closing) return;
  const message = s.lost ? "USB disconnected." :
    err.name === "SecurityError" ? "USB access blocked by the browser. Open the standalone flasher ZIP from GitHub Releases in desktop Chrome or Edge." :
    (err.message || "USB connection failed.").slice(0,210);
  status("Stopped","error");
  log(message,"error");
  notice(message + (s.started ? " Install unconfirmed. Check power and retry with Manual BOOT." :
    err.name === "SecurityError" ? "" : " Close any other serial monitor. If sync failed, try Manual BOOT."));
  await closeLink(s,false);
}
el("check").onclick = async () => {
  if (link || writing || !serialAvailable) return;
  const session = link = {};
  updateControls(true);
  el("connect").querySelector("span").textContent = "Connect ESP32";
  el("check").textContent = "Checking…";
  notice("Release BOOT. This check asks for the running firmware version.");
  status("Checking","live");
  try {
    session.port = await navigator.serial.requestPort();
    log("Checking HUNTWARE at 115200 baud. Flash unchanged.");
    const name = await Flasher.checkRunning(session.port);
    const next = name === "huntware-wroom32-1.1.0" ?
      "Open Term → Connect in NHSpectrum, then start the passive monitor in Hardware." :
      "This installer includes 1.1.0 for combined Wi-Fi and BLE activity.";
    const result = "Board replied · " + name + ". Port released. " + next;
    log(result,"success");
    notice(result,true);
  } catch (err) {
    const cancelled = !session.port && err.name === "NotFoundError";
    const message = cancelled ? "Port selection cancelled." : (err.message || "Check failed").slice(0,190);
    notice(cancelled ? "" : message);
    log(message,cancelled ? "" : "error");
  } finally {
    link = null;
    el("check").textContent = "Check HUNTWARE";
    status("Disconnected");
    updateControls(false);
  }
};
el("connect").onclick = async () => {
  if (link || !usable) return;
  const s = link = {};
  updateControls(true);
  notice("");
  status("Selecting");
  try {
    s.port = await navigator.serial.requestPort();
    status("Detecting","live");
    const manual = el("manual").checked;
    log("Port selected · 115200 baud · " + (manual ? "manual BOOT" : "automatic reset"));
    s.transport = new Espressif.Transport(s.port);
    s.loader = new Espressif.ESPLoader({
      transport:s.transport, baudrate:115200, debugLogging:false,
      terminal:{clean(){},write(){},writeLine(line){
        if (link===s && !s.closing && /^(Connecting|Running stub|Stub running|Hash of data verified)/.test(line)) log(line);
      }}
    });
    s.board = await Flasher.detect(s.loader,manual,window.HUNTWARE);
    if (s.lost) throw Error("Board disconnected");
    renderReview(s.board);
  } catch(err) {
    if (!s.port && err.name==="NotFoundError") {
      log("Port selection cancelled.");
      status("Disconnected");
      await closeLink(s,false);
    } else await fail(s,err);
  }
};
el("cancel").onclick = async () => {
  const s = link;
  if (!s?.board || s.closing || writing) return;
  await closeLink(s,true);
  status("Disconnected");
  log("Session closed. No sectors changed.");
};
function progress(stage,pct) {
  if (stage !== el("stage").textContent) log(stage);
  el("stage").textContent = stage;
  el("pct").textContent = pct + "%";
  el("progress").querySelector("progress").value = pct;
}
el("install").onclick = async () => {
  const s = link;
  if (writing || !s?.board || s.lost || s.closing || !el("accept").checked) return;
  writing = true;
  el("review").hidden = true;
  el("progress").hidden = false;
  el("description").textContent = "Keep this window open and USB power connected. Leave BOOT and EN untouched.";
  status("Installing","live");
  progress("Rechecking flash ID",0);
  try {
    s.started = true;
    await s.board.install(el("accept").checked,() => s===link && !s.lost && !s.closing,
      progress);
    await closeLink(s,true);
    status("Disconnected");
    notice("All three images verified. Release BOOT and choose Check HUNTWARE to confirm the board has started.",true);
    log("Install verified. USB port released.","success");
  } catch(err) { await fail(s,err); }
  finally { writing = false; }
};
window.addEventListener("beforeunload",e => {
  if (writing) { e.preventDefault(); e.returnValue = ""; }
});
if (serialAvailable) navigator.serial.addEventListener("disconnect", event => {
  const s = link;
  if (!s || s.closing || (s.port !== event.target && s.port !== event.port)) return;
  s.lost = true;
  if (!writing && s.board) void fail(s,Error("USB disconnected."));
});
updateControls(false);
if (usable) {
  log("Web Serial ready. HUNTWARE 1.1.0 loaded.","success");
  log("Waiting for a USB port. Detection leaves flash unchanged.");
} else {
  if (serialAvailable) {
    const reason = "Missing flasher files. Extract the entire ZIP or reload the hosted site.";
    status("Unavailable","error");
    notice(reason);
    log(reason,"error");
  } else {
    el("controls").hidden = el("health").hidden = true;
    el("desktop").hidden = false;
    el("description").textContent = "Open this link in desktop Chrome or Edge and connect the board to that computer by USB.";
    el("copySite").onclick = async () => {
      try {
        await navigator.clipboard.writeText(el("desktopUrl").textContent);
        notice("Link copied. Open it on your computer.",true);
      } catch {
        notice("Select the address above and copy it to your computer.");
      }
    };
    status("Desktop required");
    notice("For combined Wi-Fi and BLE alerts, use HUNTWARE 1.1.0 with NHSpectrum 0.16 or later.", true);
    log("USB flashing requires a secure browser with Web Serial.");
  }
}
