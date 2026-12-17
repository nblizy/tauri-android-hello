/// 一个最简的 Tauri 命令：前端通过 invoke("greet", { name }) 调用它。
#[tauri::command]
fn greet(name: &str) -> String {
    format!("你好，{name}！这条消息来自 Rust 后端 🦀")
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![greet])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
