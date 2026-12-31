/// Puts the icon inside the .exe. `icon/voxly.o` is `icon/voxly.rc` made with
/// `windres voxly.rc -O coff -o voxly.o`, kept here so building needs no resource compiler.
fn main() {
    println!("cargo:rerun-if-changed=icon/voxly.o");
    if std::env::var("CARGO_CFG_TARGET_ENV").as_deref() == Ok("gnu") {
        println!("cargo:rustc-link-arg-bins={}/icon/voxly.o", std::env::var("CARGO_MANIFEST_DIR").unwrap_or_default());
    }
}
