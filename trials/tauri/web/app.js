"use strict";

const $ = id => document.getElementById(id);
const words = {
  lock: ["Lock", "Kunci"],
  locked: ["Session locked", "Sesi terkunci"],
  unlock: ["Unlock simulation", "Buka simulasi"],
  badge: ["Offline simulation", "Simulasi lokal"],
  sessions: ["Sessions", "Sesi"],
  disconnect: ["Disconnect", "Putuskan"],
  offline: ["Host disconnected", "Host terputus"],
  compare: ["Compare the simulated host and original instance before resuming.", "Periksa host simulasi dan proses asal sebelum melanjutkan."],
  mismatch: ["Test a mismatch", "Uji jika berbeda"],
  verify: ["Identity matches", "Identitas cocok"],
  blocked: ["Connection blocked. Check the original host.", "Koneksi diblokir. Periksa host asal."],
  terminal: ["Terminal", "Terminal"],
  agent: ["Agent", "Agen"],
  ready: ["Session ready", "Sesi siap"],
  send: ["Send", "Kirim"],
  input: ["Terminal draft", "Draf terminal"],
  preview: ["Sample paste", "Contoh tempelan"],
  review: ["Review paste", "Tinjau teks yang ditempel"],
  confirm: ["Send paste", "Kirim tempelan"],
  cancel: ["Cancel", "Batal"],
  prepare: ["Preview setup", "Tinjau penyiapan"],
  setupTitle: ["Create sample folder", "Buat folder contoh"],
  setupScope: ["Simulate creating demo/ in this project. No files change. Approval expires after 60 seconds.", "Simulasikan pembuatan folder demo/ di proyek ini. Berkas tetap utuh. Persetujuan berlaku 60 detik."],
  setupExpired: ["This preview expired. Cancel it and review a new one.", "Pratinjau kedaluwarsa. Batalkan lalu tinjau kembali."],
  approveSetup: ["Approve this step", "Setujui langkah ini"],
  setup: ["Setup approved", "Penyiapan disetujui"],
  trace: ["Receiver log", "Catatan penerima"],
  sent: ["Input received", "Input diterima"],
  proposal: ["Review request", "Tinjau permintaan"],
  scope: ["Edit README.md in the sample project. Expires after 60 seconds.", "Edit README.md di proyek contoh. Berlaku selama 60 detik."],
  allow: ["Allow once", "Izinkan sekali"],
  deny: ["Deny", "Tolak"],
  allowed: ["Allowed once", "Diizinkan sekali"],
  denied: ["Denied", "Ditolak"],
  pending: ["Waiting for your decision", "Menunggu keputusan Anda"],
  idle: ["No pending request", "Tidak ada permintaan"],
  create: ["Simulate alert", "Simulasi notifikasi"],
  open: ["Review", "Tinjau"],
  stale: ["Request unavailable. Disconnect and verify the host before trying again.", "Permintaan tidak tersedia. Putuskan dan verifikasi host sebelum mencoba lagi."],
  limit: ["Paste limit is 4096 bytes.", "Batas tempelan 4096 byte."],
  warning: ["Sample data only. No commands run. Drafts clear on reload.", "Gunakan data contoh saja. Perintah tidak dijalankan. Draf terhapus saat dimuat ulang."],
  error: ["Action unavailable. Check the session. No automatic retry.", "Tindakan tidak tersedia. Periksa sesi. Tidak ada percobaan ulang otomatis."]
};

let locale = navigator.language.startsWith("id") ? 1 : 0;
const t = key => words[key][locale];

async function start() {
  const { view, browserReceiver, route } = globalThis.MythenTrial;
  const invoke = globalThis.__TAURI__?.core.invoke;
  const sample = invoke ? await invoke("trial_start") : globalThis.trialFixture;
  const receive = invoke ? action => invoke("trial_action", { action: action ?? null }) : browserReceiver(sample);
  const ui = view(sample);
  const agent = sample.sessions.find(session => session.mode === "agent");
  let state = await receive();
  let busy = false;
  let notice = "";
  const expired = new Set();
  const timers = new Map();
  const effects = { send: "sent", allow: "allowed", deny: "denied", setup: "setup" };
  const name = item => item.mode === "terminal" ? item.label : t("agent");
  const destination = item => item.id + " · " + item.account + "@" + item.address + " / " + item.workspace;
  const message = key => {
    notice = key;
    $("notice").textContent = key ? t(key) : "";
  };
  const tabs = sample.sessions.map(session => {
    const button = document.createElement("button");
    button.dataset.session = session.id;
    button.addEventListener("click", () => select(session.id));
    $("tabs").append(button);
    return { session, button };
  });

  function syncExpiry() {
    for (const timer of timers.values()) clearTimeout(timer);
    timers.clear();
    expired.clear();
    for (const [key, ms] of Object.entries(state.remaining)) {
      if (!ms) expired.add(key);
      else timers.set(key, setTimeout(() => { expired.add(key); render(); }, Math.ceil(ms)));
    }
  }

  function focusSession() {
    if (state.locked) return $("unlock").focus();
    if (state.offline.includes(ui.current.host)) return $("identity").focus();
    if (ui.current.mode === "terminal") return $(state.pending[ui.current.id] ? "setupDetails" : "draft").focus();
    $(state.pending[ui.current.id] ? "requestDetails" : "output").focus();
  }

  async function select(id) {
    if (busy || state.locked) return;
    if (id !== ui.current.id && ui.current.mode === "terminal" && state.pending[ui.current.id]) {
      await command("cancel", { id: state.pending[ui.current.id] });
      if (state.locked || state.pending[ui.current.id]) return;
    }
    ui.select(id);
    notice = "";
    render();
    focusSession();
  }

  function render() {
    document.documentElement.lang = locale ? "id" : "en";
    $("language").textContent = locale ? "EN" : "ID";
    $("language").ariaLabel = locale ? "English" : "Bahasa Indonesia";
    document.querySelectorAll("[data-text]").forEach(node => node.textContent = t(node.dataset.text));
    $("badge").textContent = t("badge") + "  /  " + (invoke ? "Tauri" : "Web") + "  /  " + sample.revision;
    $("privacy").hidden = !state.locked;
    $("workspace").hidden = state.locked;
    $("lock").hidden = state.locked;
    message(notice);
    if (state.locked) {
      $("draft").value = "";
      $("output").textContent = $("pasteText").textContent = $("requestDetails").textContent = "";
      $("events").replaceChildren();
      $("count").textContent = "";
      $("unlock").focus();
      return;
    }
    const session = ui.current;
    const isAgent = session.mode === "agent";
    const disconnected = state.offline.includes(session.host);
    const pending = state.pending[agent.id];
    const setup = !isAgent && state.pending[session.id];
    const stale = expired.has(agent.id);
    $("tabs").ariaLabel = t("sessions");
    for (const { session: item, button } of tabs) {
      const label = document.createElement("small");
      label.textContent = "VPS " + item.host + " · " + item.id;
      button.replaceChildren(label, name(item));
      button.setAttribute("aria-pressed", String(item.id === session.id));
      button.ariaLabel = name(item) + " · " + destination(item);
    }
    $("place").textContent = session.account + "@" + session.address;
    $("workspaceId").textContent = session.workspace + " / " + session.remoteId;
    $("link").textContent = t("disconnect");
    $("link").hidden = disconnected;
    $("disconnected").hidden = !disconnected;
    $("identity").textContent = destination(session) + " · " + session.remoteId + " · " + session.hostEpoch + "/" + session.controllerEpoch;
    $("session").hidden = disconnected;
    $("mode").textContent = t(session.mode) + " / " + name(session);
    $("sessionId").textContent = session.id + "  ·  " + session.remoteId;
    const lines = state.journal.filter(item => item.session === session.id).map(item =>
      item.kind === "send" ? "$ " + item.text : item.id + " · " + t(effects[item.kind]));
    $("output").textContent = "# " + t("ready") + "\n" + lines.join("\n");
    $("output").scrollTop = $("output").scrollHeight;
    $("terminal").hidden = isAgent;
    $("draft").ariaLabel = t("input") + " · " + session.id;
    if ($("draft").value !== ui.draft) $("draft").value = ui.draft;
    $("draft").readOnly = !!ui.preview || !!setup;
    $("send").disabled = $("draft").readOnly || !ui.draft;
    $("tools").hidden = $("draft").readOnly;
    $("paste").hidden = !ui.preview;
    $("pasteTitle").textContent = t("review") + " · " + destination(session);
    $("pasteText").textContent = ui.preview?.text || "";
    $("setup").hidden = !setup;
    $("setupTarget").textContent = setup ? destination(session) : "";
    $("setupDetails").textContent = t(expired.has(session.id) ? "setupExpired" : "setupScope");
    $("approveSetup").disabled = !setup || expired.has(session.id);
    $("approval").hidden = !isAgent || !pending;
    $("requestDetails").textContent = pending ? destination(agent) + " / " + pending + " · " + t(stale ? "stale" : "scope") : "";
    $("allow").disabled = $("deny").disabled = !pending || stale;
    $("agentName").textContent = name(agent) + " · " + agent.id;
    $("agentState").textContent = t(state.offline.includes(agent.host) ? "offline" : pending ? (stale ? "stale" : "pending") : "idle");
    $("alert").classList.toggle("pending", !!pending);
    $("request").textContent = t(pending ? "open" : "create");
    $("request").hidden = (isAgent && !!pending) || state.offline.includes(agent.host);
    $("count").textContent = state.journal.length;
    $("events").replaceChildren(...state.journal.map(({ session, id, kind }) => {
      const row = document.createElement("li");
      Object.assign(row.dataset, { session, id, kind });
      const origin = document.createElement("code");
      origin.textContent = session + " / " + id;
      row.append(origin, t(effects[kind]));
      return row;
    }));
  }

  async function submit(action, failure = "error") {
    if (busy) return;
    busy = true;
    notice = "";
    const wasPaste = !!ui.preview;
    try {
      state = await receive(action);
      if (action.op === "send" && !wasPaste && ui.draft === action.text) ui.draft = "";
      if (action.op !== "request") ui.cancelPaste();
    } catch {
      notice = failure;
      ui.cancelPaste();
      try { state = await receive(); } catch { state.locked = true; state.remaining = {}; }
    } finally {
      busy = false;
      syncExpiry();
      render();
      if (action.op !== "request" || ui.current.id === agent.id) focusSession();
    }
  }

  const command = (op, data = {}, session = ui.current) =>
    submit({ op, target: route(session), revision: state.revision, ...data });
  function preview(text) {
    if (busy || state.locked || ui.preview || state.pending[ui.current.id]) return;
    try {
      ui.openPaste(text);
      render();
      $("cancel").focus();
    } catch { message("limit"); }
  }
  $("language").onclick = () => { locale = 1 - locale; render(); };
  $("draft").oninput = event => { ui.draft = event.target.value; $("send").disabled = !ui.draft; };
  $("draft").onpaste = event => {
    event.preventDefault();
    preview(event.clipboardData.getData("text/plain"));
  };
  $("preview").onclick = () => preview("pending-paste\nsecond line");
  $("prepare").onclick = () => command("prepare", { id: "setup-" + state.revision });
  $("cancelSetup").onclick = () => command("cancel", { id: state.pending[ui.current.id] });
  $("approveSetup").onclick = () => command("setup", { id: state.pending[ui.current.id] });
  $("cancel").onclick = () => { ui.cancelPaste(); render(); $("draft").focus(); };
  $("confirm").onclick = () => submit(ui.pasteAction(state, "paste-" + state.revision));
  $("send").onclick = () => command("send", { id: "send-" + state.revision, text: ui.draft });
  $("request").onclick = () => state.pending[agent.id] ? select(agent.id) :
    command("request", { id: "edit-" + state.revision }, agent);
  $("allow").onclick = () => command("allow", { id: state.pending[agent.id] });
  $("deny").onclick = () => command("deny", { id: state.pending[agent.id] });
  $("link").onclick = () => command("disconnect");
  $("verify").onclick = () => command("verify");
  $("mismatch").onclick = () => {
    const changed = route(ui.current);
    changed.hostEpoch++;
    return submit({ op: "verify", target: changed, revision: state.revision }, "blocked");
  };
  $("lock").onclick = () => command("lock");
  $("unlock").onclick = () => command("unlock");
  syncExpiry();
  render();
}

start().catch(() => { $("notice").textContent = t("error"); });
