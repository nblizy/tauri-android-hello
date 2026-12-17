const tauri = window.__TAURI__;
const invoke = tauri?.core?.invoke;
const $ = (id) => document.getElementById(id);

const RING_LENGTH = 326.73;

const STATUS = {
  1: "未知",
  2: "充电中",
  3: "放电中",
  4: "未充电",
  5: "已充满",
};

const HEALTH = {
  1: "未知",
  2: "良好",
  3: "过热",
  4: "已损坏",
  5: "电压过高",
  6: "未知故障",
  7: "过冷",
};

const PLUGGED = {
  0: "电池供电",
  1: "交流充电器",
  2: "USB",
  4: "无线充电",
  8: "底座",
};

const isNum = (v) => typeof v === "number" && Number.isFinite(v);

function setText(id, text, muted = false) {
  const el = $(id);
  if (!el) return;
  el.textContent = text;
  el.classList.toggle("muted", muted);
}

function setTile(tileId, text, unavailable) {
  const tile = $(tileId);
  if (tile) tile.classList.toggle("unavailable", unavailable);
  const value = tile?.querySelector(".tile-value span");
  if (value) value.textContent = text;
}

function fmt(value, digits = 0) {
  if (!isNum(value)) return { text: "不支持", ok: false };
  return { text: value.toFixed(digits), ok: true };
}

const RESTRICTED_LABEL = {
  stateOfHealth: "健康度",
  currentNowMa: "瞬时电流",
  currentAverageMa: "平均电流",
  chargeCounterMah: "电量计剩余电荷",
  energyMwh: "剩余能量",
  capacityPercent: "电量百分比",
  chargeTimeMinutes: "预计充满时间",
};

function render(info) {
  const restricted = Array.isArray(info.restricted) ? info.restricted : [];
  const denied = (name) => restricted.includes(name);
  const fallback = (name) => (denied(name) ? "需权限" : "不支持");

  const level = isNum(info.level) && info.level >= 0 ? Math.min(100, info.level) : null;
  const gauge = $("gauge");
  const ring = $("ring");

  if (level !== null) {
    $("level").textContent = String(level);
    ring.style.strokeDashoffset = String(RING_LENGTH * (1 - level / 100));
    gauge.classList.toggle("low", level <= 20);
    gauge.classList.toggle("mid", level > 20 && level <= 50);
  } else {
    $("level").textContent = "--";
  }

  const statusText = STATUS[info.status] || "未知";
  $("status").textContent = statusText;
  const pill = $("status-pill");
  pill.classList.toggle("charging", info.status === 2);
  pill.classList.toggle("discharging", info.status === 3);
  pill.classList.toggle("full", info.status === 5);

  // 温度
  const temp = fmt(info.temperatureC, 1);
  setTile("tile-temp", temp.text, !temp.ok);
  setText(
    "temp-hint",
    temp.ok ? (info.temperatureC >= 40 ? "温度偏高，注意散热" : "系统电池广播") : "该机型未提供"
  );

  // 电压
  const voltageV = isNum(info.voltageMv) && info.voltageMv > 0 ? info.voltageMv / 1000 : null;
  const voltage = fmt(voltageV, 2);
  setTile("tile-voltage", voltage.text, !voltage.ok);
  setText("voltage-hint", voltage.ok ? `${info.voltageMv} mV` : "该机型未提供");

  // 电流（不同机型符号约定不同：小米充电时 current_now 可能为负，这里统一显示绝对值）
  const currentAbs = isNum(info.currentNowMa) ? Math.abs(info.currentNowMa) : null;
  const current = fmt(currentAbs, 0);
  setTile("tile-current", current.ok ? current.text : fallback("currentNowMa"), !current.ok);
  if (isNum(info.currentAverageMa)) {
    setText("current-hint", `平均 ${Math.abs(info.currentAverageMa).toFixed(0)} mA`);
  } else {
    setText("current-hint", denied("currentAverageMa") ? "平均电流 需权限" : "平均电流不支持");
  }

  // 功率 = |电流(A)| × 电压(V)
  let watts = null;
  if (isNum(info.currentNowMa) && isNum(voltageV)) {
    watts = Math.abs(info.currentNowMa / 1000) * voltageV;
  }
  const power = fmt(watts, 2);
  setTile("tile-power", power.text, !power.ok);
  $("power-label").textContent = info.isCharging ? "充电功率" : "放电功率";
  $("power").textContent = power.ok
    ? `${info.isCharging ? "充电中" : "未在充电"} · 电池侧约 ${power.text} W`
    : `${statusText} · 功率数据不可用`;

  // 健康状态枚举
  const healthText = HEALTH[info.health] || "未知";
  $("health-badge").textContent = healthText;
  $("health-badge").classList.toggle("bad", info.health > 2 && info.health !== 1);

  // 健康度百分比
  const soh = fmt(info.stateOfHealth, 0);
  setTile("tile-soh", soh.ok ? soh.text : fallback("stateOfHealth"), !soh.ok);
  setText(
    "soh-hint",
    soh.ok
      ? info.stateOfHealthSource === "sysfs"
        ? "内核节点估算（满充 / 设计）"
        : "系统上报（满充 / 额定）"
      : denied("stateOfHealth")
        ? "系统未对应用开放"
        : "满充容量 / 额定容量"
  );

  // 循环次数
  const cycles = fmt(info.cycleCount, 0);
  setTile("tile-cycles", cycles.ok ? cycles.text : "不支持", !cycles.ok);
  setText("cycles-hint", cycles.ok && info.cycleCountSource === "sysfs" ? "内核节点读取" : "系统上报值");

  // 明细
  if (isNum(info.chargeCounterMah)) {
    setText("charge-counter", `${info.chargeCounterMah.toFixed(0)} mAh`, false);
  } else {
    setText("charge-counter", fallback("chargeCounterMah"), true);
  }

  if (isNum(info.energyMwh)) {
    setText(
      "energy",
      info.energyMwh >= 1000
        ? `${(info.energyMwh / 1000).toFixed(2)} Wh`
        : `${info.energyMwh.toFixed(0)} mWh`,
      false
    );
  } else {
    setText("energy", fallback("energyMwh"), true);
  }

  setText(
    "current-avg",
    isNum(info.currentAverageMa)
      ? `${Math.abs(info.currentAverageMa).toFixed(0)} mA`
      : fallback("currentAverageMa"),
    !isNum(info.currentAverageMa)
  );

  if (isNum(info.chargeTimeMinutes)) {
    const mins = Math.round(info.chargeTimeMinutes);
    setText(
      "charge-time",
      mins >= 60 ? `${Math.floor(mins / 60)} 小时 ${mins % 60} 分` : `${mins} 分钟`
    );
  } else {
    setText(
      "charge-time",
      denied("chargeTimeMinutes") ? "需权限" : info.isCharging ? "系统未估算" : "未在充电",
      true
    );
  }

  setText("plugged", PLUGGED[info.plugged] ?? "未知", !PLUGGED[info.plugged]);
  setText("technology", info.technology || "未知", !info.technology);
  setText("present", info.present === false ? "否" : "是");
  setText("android", `Android ${info.androidRelease || "未知"}（API ${info.sdkInt ?? "?"}）`);
  setText("build", info.buildDisplay || "未知");

  const model = [info.manufacturer, info.model].filter(Boolean).join(" ");
  $("device").textContent = model || "未知设备";
  $("footer-device").textContent = model || "--";

  $("updated").textContent = `更新于 ${new Date().toLocaleTimeString("zh-CN", {
    hour12: false,
  })}`;
}

function setBanner(text) {
  const el = $("banner");
  if (!text) {
    el.hidden = true;
    return;
  }
  el.textContent = text;
  el.hidden = false;
}

async function refresh(showSpinner = true) {
  const btn = $("refresh");
  if (showSpinner) btn.classList.add("spinning");
  try {
    if (!invoke) {
      setBanner("浏览器预览模式：请在 Android 设备上安装 APK 查看真实电池数据。");
      return;
    }
    const info = await invoke("get_battery_info");
    const restricted = Array.isArray(info.restricted) ? info.restricted : [];
    if (restricted.length) {
      const names = restricted.map((n) => RESTRICTED_LABEL[n] || n).join("、");
      setBanner(`系统未向应用开放以下字段：${names}；其余信息已正常读取。`);
    } else {
      setBanner("");
    }
    render(info);
  } catch (error) {
    setBanner(`读取电池信息失败：${error}`);
  } finally {
    if (showSpinner) {
      setTimeout(() => btn.classList.remove("spinning"), 450);
    }
  }
}

$("refresh").addEventListener("click", () => refresh(true));

let timer = setInterval(() => refresh(false), 5000);

document.addEventListener("visibilitychange", () => {
  if (document.hidden) {
    clearInterval(timer);
  } else {
    refresh(false);
    timer = setInterval(() => refresh(false), 5000);
  }
});

refresh(true);
