package com.floracle.floracleapi.push;

/** Sends one push notification. Kept as an interface so tests never hit the network. */
public interface PushGateway {
    void send(String token, String title, String body);
}