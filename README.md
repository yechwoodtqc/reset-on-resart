# Reset on Restart

Android 6 / API 23 single-APK experiment implementing a real Android AccountManager account and SyncManager sync adapter.

## Request path

1. Enable this app as a Device Administrator.
2. Press **CREATE DEVICE SYNC ACCOUNT** to register a local account owned by this APK.
3. Press **TEST SYNC ADAPTER (NO WIPE)**. Android SyncManager must invoke the declared adapter; diagnostics record the invocation without wiping.
4. Only after the non-destructive test succeeds, use **EXCHANGE-STYLE WIPE THROUGH SYNC** and confirm.
5. The app persists a one-shot request and calls ContentResolver.requestSync() for its account and authority.
6. Android SyncManager starts ResetSyncAdapterService in the `:sync` process. The adapter calls the private AIDL policy service in `:policy`.
7. The policy service verifies the one-shot and active Device Admin wipe-data policy, consumes the pending marker durably, and only then calls DevicePolicyManager.wipeData().

There is no BOOT_COMPLETED receiver and no startup receiver that calls wipeData(). The sync adapter is registered with Android's account/sync framework; the account is local and has no Exchange server or EAS endpoint. This reproduces a real Android account + SyncManager worker + policy-service IPC route, but not Microsoft's EAS Provision protocol, server acknowledgement, or Exchange's own package identity. A same-APK sync adapter does not gain extra Device Policy privileges.

## Critical limits

- A successful build or SyncManager invocation does not prove LG firmware will accept/retain a wipe request until manual restart.
- The one-shot is cleared immediately before wipeData() to prevent SyncManager retries from issuing a second wipe after reboot.
- The current Exchange-style button uses flags `0` (internal reset only); it deliberately does not request `WIPE_EXTERNAL_STORAGE`, protecting removable SD-card contents.
- Do not test destructive actions on the only copy of important data.

## Diagnostics

The app records chronological events covering account creation, sync invocation, pending-request state, Binder delivery, Device Admin checks, and the result/exception from wipeData().

## Build

GitHub Actions builds a debug APK and publishes it as an artifact.
