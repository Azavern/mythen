fn main() {
    println!("cargo:rerun-if-changed=../../../tests/fixtures/switch_during_paste.json");
    tauri_build::build()
}
