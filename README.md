# moi-myket-billing

**0.4.0** for moi 2.0.0-beta.1 · [API reference](https://moi-meta.github.io/moi/v2.0.0-beta.1/#moi-myket-billing@0.4.0) · [Registry](https://moi-meta.github.io/moi-registry/?package=moi-myket-billing@0.4.0) · [For moi 1.1](https://github.com/moi-meta/moi-myket-billing/tree/v0.3.0)

One-time Myket purchases and inventory restoration for moi Android apps.

The [sample app](example/main.moi) on `main` uses [moi 2.0.0-beta.1 syntax](https://github.com/moi-meta/moi/blob/v2.0.0-beta.1/docs/language.md). For older SDKs, use the matching package tag.

[Install 0.4.0](https://github.com/moi-meta/moi-myket-billing/releases/tag/v0.4.0) with moi 2.0.0-beta.1. Targets Android arm64-v8a and x86_64. This is an independent community adapter using moi’s experimental [native view host](https://github.com/moi-meta/moi/blob/v0.60.1/docs/native-views.md).

The [editor metadata](moi-editor.json) ships with this version. Run `moi deps .` in your project to load it in VS Code and Zed.

## Try the [sample](example/main.moi)

Copy [example](example/) into a writable directory and run the commands below there. Replace the sample application ID and product with your registered test app and non-consumable SKU. Set `MOI_PUBLIC_MYKET_PUBLIC_KEY` to the store’s base64 RSA public key without PEM headers. Use a licensed tester and a store-approved build to exercise checkout. The sample displays status only. It never grants access or acknowledges payments. Public settings are visible in the APK. Never put signing keys, service credentials or server secrets in the manifest.

```sh
moi add moi-myket-billing@0.4.0 --flavor myket
moi build . --flavor myket --target arm64-v8a --release --write-lock
# Review the resolved dependencies and SHA-256 values before packaging.
moi build . --flavor myket --target arm64-v8a --release --offline
```

Use `x86_64` for the emulator. Commit the project pins and Maven locks per mode and ABI. [Sign the release](https://github.com/moi-meta/moi/blob/v0.60.1/docs/distribution.md) before installation. Keep Android imports inside Android targets. Importing the library activates its native dependencies. Install the matching pair in one flavor if desired and keep the two stores in separate flavors.

```scheme
(import moi-myket-billing:billing)

(billing/session :store product public-key #f)
```

## API

Mount `(billing/session key product public-key request)` once as a child of a root stack. It returns an invisible, non-interactive 1 dp anchor. Use a stable key. Remount with a fresh key when changing credentials or product. One session handles one non-consumable product. Subscriptions, consumables and multi-product checkout are outside this release.

Start with `#f`. Put `(billing/refresh 1)` in the model to restore purchases. After displaying the localized price and receiving a user action, send `(billing/purchase 2)`. Increment the positive serial for each command across all actions. The initial render only queries inventory, even with a restored purchase request. A resumed activity refreshes inventory. Wait for a result before sending another command.

Handle `(native-view key kind data width height)` from your reducer. The kind and data are strings.

| Kind | Data and handling |
| --- | --- |
| `unowned` | Inventory did not include this product. |
| `available` | Show this localized price before enabling checkout. |
| `cancelled` | The buyer cancelled checkout. |
| `owned` | Token for a verified purchase, including restored inventory. |
| `error` | Report a failure or retry later. An error says nothing about ownership. |

The [Myket SDK](https://github.com/myketstore/myket-billing-client) checks the receipt signature. The adapter checks package, product, purchase state, token and the fresh checkout nonce. Verify tokens with a trusted backend before granting durable access. Approve only `ir.myket` at `https://maven.myket.ir` in the project’s `androidRepositories`, as shown in the sample.

Events may repeat or be lost. Reconcile inventory on return and handle revocation through the store. Never log purchase tokens. The adapter keeps no persistent entitlement cache. Use server-side idempotency and separate unknown, pending and unowned states.

## Dependencies and checks

This package pins only its direct SDK dependencies. Gradle selects transitive versions for the app. After an upgrade, regenerate and review the locks for each affected build mode, flavor and ABI before committing them. Check both classpaths and the artifact digests. Normal builds verify the existing locks.

Myket Billing 2.2 contributes the billing permission, market visibility and payment activities. Its own dependencies include Google’s advertising ID library. It does not require Tapsell.
Check the merged manifest and [exact Maven pins](moi-package.json). Review vendor terms and data disclosures before distributing. The wrapper is MIT licensed. Third-party SDKs retain their own terms.

For the host checks, use [moi 2.0.0-beta.1](https://github.com/moi-meta/moi/blob/v2.0.0-beta.1/docs/testing.md#testing-an-app). Run `scheme --libdirs "path/to/moi/scheme;src" --script tests/check.ss` with Chez on Windows. Use a colon between directories on Unix. This checks request construction and validation. Test lifecycle and error paths on Android. Use sandbox accounts to verify cancellation, restoration and interrupted checkout before production.

## Public API

Select a call for its parameters, return value, examples and source. For local help use `moi api list moi-myket-billing`.

### `moi-myket-billing`

`(import moi-myket-billing:myket-billing)`

| Call | Purpose |
| --- | --- |
| [`(myket-billing/purchase serial)`](https://moi-meta.github.io/moi/v2.0.0-beta.1/#moi-myket-billing@0.4.0/purchase) | Request checkout in response to a user action after showing the available price. Advance the request serial. |
| [`(myket-billing/refresh serial)`](https://moi-meta.github.io/moi/v2.0.0-beta.1/#moi-myket-billing@0.4.0/refresh) | Query ownership and localized price. Increase the positive serial across all requests to this session. |
| [`(myket-billing/session key product public-key action)`](https://moi-meta.github.io/moi/v2.0.0-beta.1/#moi-myket-billing@0.4.0/session) | Mount one non-consumable product in a root stack. Pass a stable key, SKU, base64 store public key and #f or a numbered request. Use a new key for another product. |
