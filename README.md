# Reset on Restart

Android 6 / API 23 Device Administrator app for an explicitly requested factory reset.

## Exchange-style reset sequence

1. Enable this app as a Device Administrator.
2. Press **EXCHANGE WIPE NOW** and confirm.
3. The app immediately calls `DevicePolicyManager.wipeData(DevicePolicyManager.WIPE_EXTERNAL_STORAGE)`, matching the Exchange remote-wipe API call.
4. Android handles the reset request through its system reset/recovery path. If the restriction app blocks the immediate reset/restart action but the recovery request remains queued, manually restart the phone.

There is deliberately **no BOOT_COMPLETED reset receiver**. Sending a new wipe request after Android has finished booting is not the Exchange sequence and is too late for the behavior being reproduced.

## Important

This is a destructive factory-reset request and may erase external storage, including a removable SD card. A normal return from `wipeData()` does not prove that LG firmware accepted or queued the reset. The exact blocked-then-manual-restart behavior must be verified on the LG Exalt.

## Build

GitHub Actions builds a debug APK and publishes it as a workflow artifact.
