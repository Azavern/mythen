mod receiver;

use receiver::{Action, Receiver, Snapshot};
use serde_json::Value;
use std::sync::Mutex;
use std::time::Instant;

const FIXTURE: &str = include_str!("../../../../tests/fixtures/switch_during_paste.json");

struct Trial {
    start: Instant,
    receiver: Mutex<Receiver>,
}

fn fixture() -> Value {
    serde_json::from_str(FIXTURE).expect("built-in fixture")
}

fn create_receiver() -> Receiver {
    let data = fixture();
    let routes = data["sessions"].as_array().expect("sessions").iter().map(|row| {
        let target = serde_json::from_value(row.clone()).expect("session identity");
        let mode = serde_json::from_value(row["mode"].clone()).expect("session mode");
        (target, mode)
    }).collect();
    Receiver::new(routes)
}

#[tauri::command]
fn trial_start() -> Value {
    let data = fixture();
    serde_json::json!({
        "sessions": data["sessions"],
        "selected": data["selected"],
        "revision": data["revision"]
    })
}

#[tauri::command]
fn trial_action(state: tauri::State<'_, Trial>, action: Option<Action>) -> Result<Snapshot, &'static str> {
    let mut receiver = state.receiver.lock().map_err(|_| "unavailable")?;
    if let Some(event) = action {
        receiver.apply(event, state.start.elapsed())?;
    }
    Ok(receiver.snapshot(state.start.elapsed()))
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .manage(Trial { start: Instant::now(), receiver: Mutex::new(create_receiver()) })
        .invoke_handler(tauri::generate_handler![trial_start, trial_action])
        .run(tauri::generate_context!())
        .expect("failed to start Mythen trial");
}
