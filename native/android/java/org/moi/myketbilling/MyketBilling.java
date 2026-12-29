package org.moi.myketbilling;

import android.app.Activity;
import org.json.JSONException;
import org.json.JSONObject;
import org.moi.scheme.MoiService;
import ir.myket.billingclient.IabHelper;
import ir.myket.billingclient.util.Purchase;
import ir.myket.billingclient.util.SkuDetails;
import java.util.Collections;
import java.util.UUID;

/** One non-consumable product per mounted session. No entitlement cache. */
public final class MyketBilling implements MoiService {
    private Activity activity;
    private Channel channel;
    private String sku, publicKey;
    private long serial;
    private boolean closed, resumed, busy, refreshing;
    private boolean available;

    @Override public void attach(Activity owner, Channel sink) {
        activity = owner;
        channel = sink;
    }

    private void emit(String event, String value) {
        if (!closed && !channel.emit(event, value))
            channel.emit("error", "delivery-failed");
    }

    @Override public void update(String settings, boolean rtl) {
        try {
            JSONObject data = new JSONObject(settings);
            String product = data.getString("product");
            String key = data.getString("publicKey");
            long next = data.getLong("serial");
            String action = data.getString("action");
            if (sku == null) {
                if (product.trim().isEmpty() || key.trim().isEmpty()) {
                    emit("error", "missing-configuration");
                    return;
                }
                sku = product;
                publicKey = key;
                // A remount may restore the last model. Never repeat a checkout.
                serial = next;
                if (resumed) sync();
                return;
            }
            if (!sku.equals(product) || !publicKey.equals(key)) {
                emit("error", "change-session-key");
                return;
            }
            if (next <= serial) return;
            serial = next;
            if (!resumed || busy) { emit("error", "busy"); return; }
            switch (action) {
                case "refresh": sync(); break;
                case "buy":
                    String reference = data.has("payload") ? data.getString("payload") : "";
                    if (!reference.isEmpty() && !reference.matches("[A-Za-z0-9_-]{16,128}")) {
                        emit("error", "invalid-payload");
                        break;
                    }
                    if (available) execute(() -> buy(reference));
                    else emit("error", "not-available");
                    break;
                default: emit("error", "invalid-command");
            }
        } catch (JSONException ex) {
            emit("error", "invalid-settings");
        }
    }

    @Override public void resume() {
        resumed = true;
        if (sku != null) sync();
    }
    @Override public void pause() { resumed = false; }

    private void execute(Runnable work) {
        busy = true;
        try { work.run(); }
        catch (RuntimeException ex) { failed("store-unavailable"); }
    }
    private void sync() {
        if (closed) return;
        if (busy || !resumed) { refreshing = true; return; }
        refreshing = false;
        available = false;
        execute(this::inventory);
    }
    private void finish() {
        busy = false;
        if (refreshing && resumed) sync();
    }
    private void failed(String reason) {
        available = false;
        emit("error", reason);
        finish();
    }
    private void priced(String price) {
        if (price == null || price.isEmpty()) { failed("missing-price"); return; }
        available = true;
        emit("available", price);
        finish();
    }
    private void purchased(String token, boolean acknowledged) {
        available = false;
        emit(acknowledged ? "owned" : "purchased", token);
        finish();
    }

    private IabHelper helper;
    private boolean connected;

    private void inventory() {
        if (connected) { query(); return; }
        disconnect();
        IabHelper client = new IabHelper(activity, publicKey);
        helper = client;
        client.startSetup(result -> channel.onUi(() -> {
            if (client != helper) return;
            connected = result.isSuccess();
            if (connected) execute(this::query);
            else failed("store-unavailable");
        }));
    }

    // IabHelper checks the signature with the supplied public key. Bind
    // each result to this app, SKU and (for a new checkout) our nonce.
    private boolean valid(Purchase item) {
        return item != null && item.getPurchaseState() == 0
            && sku.equals(item.getSku()) && activity.getPackageName().equals(item.getPackageName())
            && item.getToken() != null && !item.getToken().isEmpty();
    }

    private void query() {
        helper.queryInventoryAsync(true, Collections.singletonList(sku), (result, inventory) ->
            channel.onUi(() -> {
                if (!result.isSuccess() || inventory == null) {
                    connected = false;
                    failed("inventory-failed");
                    return;
                }
                Purchase item = inventory.getPurchase(sku);
                if (item != null) {
                    if (valid(item)) purchased(item.getToken(), true);
                    else failed("invalid-receipt");
                    return;
                }
                emit("unowned", sku);
                SkuDetails details = inventory.getSkuDetails(sku);
                if (details != null) priced(details.getPrice());
                else failed("product-unavailable");
            }));
    }

    private void buy(String reference) {
        available = false;
        String nonce = reference.isEmpty() ? UUID.randomUUID().toString() : reference;
        helper.launchPurchaseFlow(activity, sku, (result, item) -> channel.onUi(() -> {
            if (result.isSuccess() && valid(item) && nonce.equals(item.getDeveloperPayload())) {
                purchased(item.getToken(), true);
            } else {
                if (result.getResponse() == IabHelper.IABHELPER_USER_CANCELLED
                        || result.getResponse() == IabHelper.BILLING_RESPONSE_RESULT_USER_CANCELED)
                    emit("cancelled", sku);
                else emit("error", "checkout-failed");
                refreshing = true;
                finish();
            }
        }), nonce);
    }

    private void disconnect() {
        connected = false;
        IabHelper old = helper;
        helper = null;
        if (old != null) old.dispose();
    }

    @Override public void close() {
        closed = true;
        resumed = false;
        activity = null;
        publicKey = null;
        disconnect();
    }
}
