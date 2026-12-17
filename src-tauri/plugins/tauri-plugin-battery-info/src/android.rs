use serde::de::DeserializeOwned;
use tauri::{
    plugin::{PluginApi, PluginHandle},
    AppHandle, Runtime,
};

use crate::Result;

pub struct Battery<R: Runtime>(PluginHandle<R>);

pub fn init<R: Runtime, C: DeserializeOwned>(
    _app: &AppHandle<R>,
    api: PluginApi<R, C>,
) -> Result<Battery<R>> {
    let handle = api.register_android_plugin("com.nblizy.battery", "BatteryPlugin")?;
    Ok(Battery(handle))
}

impl<R: Runtime> Battery<R> {
    pub fn get_info(&self) -> Result<serde_json::Value> {
        self.0
            .run_mobile_plugin("getInfo", ())
            .map_err(Into::into)
    }
}
