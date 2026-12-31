# talia — one-time Windows setup for the Rust toolchain needed to build tinyasr.
# Run in PowerShell:   .\scripts\setup-windows.ps1
# (If scripts are blocked:  powershell -ExecutionPolicy Bypass -File .\scripts\setup-windows.ps1)

$ErrorActionPreference = "Stop"
$cargoBin = Join-Path $env:USERPROFILE ".cargo\bin"
$rustupExe = Join-Path $cargoBin "rustup.exe"

if (-not (Test-Path $rustupExe)) {
    Write-Host "== rustup not found at $cargoBin — installing Rust (stable) ==" -ForegroundColor Cyan
    $init = Join-Path $env:TEMP "rustup-init.exe"
    Invoke-WebRequest -Uri "https://win.rustup.rs/x86_64" -OutFile $init -UseBasicParsing
    & $init -y --default-toolchain stable
} else {
    Write-Host "== rustup found at $rustupExe ==" -ForegroundColor Green
}

# make rustup/cargo visible in THIS session (PATH registry changes only reach new terminals)
$env:Path = "$cargoBin;" + $env:Path

Write-Host "== installing Rust Android targets =="
& $rustupExe target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android

Write-Host "== versions =="
& $rustupExe --version
& (Join-Path $cargoBin "cargo.exe") --version

Write-Host ""
Write-Host "Done! Now COMPLETELY close Android Studio (all windows) and reopen it, then Rebuild." -ForegroundColor Yellow
Write-Host "PATH changes only reach Android Studio after a full restart."
