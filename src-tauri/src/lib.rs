/// 读取设备电池信息：Android 端通过本地 Kotlin 插件调用 BatteryManager。
#[tauri::command]
fn get_battery_info(app: tauri::AppHandle) -> Result<serde_json::Value, String> {
    #[cfg(target_os = "android")]
    {
        tauri_plugin_battery_info::BatteryExt::battery(&app)
            .get_info()
            .map_err(|e| e.to_string())
    }

    #[cfg(not(target_os = "android"))]
    {
        let _ = app;
        Err("电池信息仅在 Android 设备上可用".into())
    }
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_battery_info::init())
        .invoke_handler(tauri::generate_handler![get_battery_info])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
