package com.pulseport.push;

/**
 * What a push shows (D85): title and body as in the in-app notification, the notification type and
 * the in-app path to open on tap (link). Sent as JSON to browsers and as notification + data to FCM.
 */
public record PushMessage(String title, String body, String type, String link) {

    /** Delivery outcome of one device: GONE means the device is no longer valid and is removed. */
    public enum Result { SENT, GONE, FAILED }
}
