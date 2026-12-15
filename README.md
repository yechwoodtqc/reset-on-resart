# Reset on Restart

Android 6 / API 23 Device Administrator app for an explicitly requested factory reset.

## Exchange-inspired request path

1. Enable this app as a Device Administrator.
2. Press **EXCHANGE WIPE NOW** and confirm.
3. The activity binds to the app's private ResetPolicyService through an AIDL Binder interface.
4. The policy service runs in a separate Android process (`:policy`) inside the same APK and package. It verifies that this package's Device Admin is active, then calls `DevicePolicyManager.wipeData(WIPE_EXTERNAL_STORAGE)`.

This keeps everything in one installable APK. It reproduces the worker-to-policy-service IPC separation used by Exchange, but it does **not** reproduce Exchange's separate Email package, UID, account, or server-side EAS Provision event. The separate process has the same app UID and does not gain additional Android privileges.

There is deliberately **no BOOT_COMPLETED reset receiver**, no automatic wipe on startup, and no second reset request after boot. The wipe is only requested after the user confirms it in the app.

## Important

This is a destructive factory-reset request and may erase external storage, including a removable SD card. Android 6 still enforces the active Device Admin and wipe-data policy. A normal return from `wipeData()` does not prove that LG firmware accepted or queued the reset. Whether the LG Exalt's restriction app permits the request to remain queued until a manual restart must be verified on the phone.

## Build

GitHub Actions builds a debug APK and publishes it as a workflow artifact.
