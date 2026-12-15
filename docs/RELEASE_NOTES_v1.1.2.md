# SalahSL v1.1.2

Bugfix release fixing in-app update installation on phones with third-party file managers such as SHAREit.

## What's Fixed
- **Direct System Package Installer for In-App Updates:** Upgraded in-app APK installation to use Android's official `PackageInstaller` Session API (with a system-installer-pinned fallback). Verified updates now always open Android's genuine system update dialog instead of being intercepted by SHAREit or third-party file browsers.
