use tauri::{
    plugin::{Builder, TauriPlugin},
    Manager, Runtime,
};

pub use error::{Error, Result};
mod error;

#[cfg(target_os = "android")]
mod android;
#[cfg(target_os = "android")]
pub use android::Battery;

#[cfg(not(target_os = "android"))]
pub struct Battery<R: Runtime>(std::marker::PhantomData<R>);

#[cfg(not(target_os = "android"))]
impl<R: Runtime> Battery<R> {
    pub fn get_info(&self) -> Result<serde_json::Value> {
        Err(Error::Unsupported)
    }
}

/// Extensions to `App`, `AppHandle` and `Window` to access the battery API.
pub trait BatteryExt<R: Runtime> {
    fn battery(&self) -> &Battery<R>;
}

impl<R: Runtime, T: Manager<R>> BatteryExt<R> for T {
    fn battery(&self) -> &Battery<R> {
        self.state::<Battery<R>>().inner()
    }
}

/// Initializes the plugin.
pub fn init<R: Runtime>() -> TauriPlugin<R> {
    Builder::new("battery-info")
        .setup(|app, api| {
            #[cfg(target_os = "android")]
            let battery = android::init(app, api)?;

            #[cfg(not(target_os = "android"))]
            let battery = {
                let _ = (app, api);
                Battery::<R>(std::marker::PhantomData)
            };

            app.manage(battery);
            Ok(())
        })
        .build()
}
