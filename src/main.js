const tauri = window.__TAURI__;
const $ = (id) => document.getElementById(id);

let count = 0;
$("counter").addEventListener("click", () => {
  count += 1;
  $("counter").textContent = `点击次数：${count}`;
});

$("greet").addEventListener("click", async () => {
  const name = $("name").value.trim() || "Android";
  const out = $("result");

  if (tauri?.core?.invoke) {
    try {
      out.textContent = await tauri.core.invoke("greet", { name });
    } catch (error) {
      out.textContent = `调用失败：${error}`;
    }
  } else {
    // 在普通浏览器里直接打开 index.html 时的降级显示
    out.textContent = `你好，${name}！（浏览器预览模式，未连接到 Rust 后端）`;
  }
});

const isAndroid = /Android/i.test(navigator.userAgent);
$("env").textContent = [
  isAndroid ? "Android 设备" : "非 Android 设备",
  tauri ? "Tauri 运行时" : "浏览器预览（未连接 Rust 后端）",
].join(" · ");
