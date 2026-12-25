package com.yelora.testeloper.sdk;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONObject;

/** A minimal JSON client on HttpURLConnection, so the SDK brings no HTTP library into the host app. Worker thread only. */
final class Http {
    static final String TOKEN_HEADER = "X-Testeloper-Sdk-Token";
    static final String SEQUENCE_HEADER = "X-Testeloper-Seq";
    static final String SIGNATURE_HEADER = "X-Testeloper-Signature";

    static final class Response {
        final int code;
        final JSONObject body;

        Response(int code, JSONObject body) {
            this.code = code;
            this.body = body;
        }

        boolean ok() {
            return code >= 200 && code < 300;
        }
    }

    /** Signs the exact request bytes; returns {sequence, signature}, or null to send unsigned. */
    interface Signer {
        String[] sign(String method, String path, byte[] body);
    }

    private final String baseUrl;

    Http(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    Response post(String path, JSONObject body, String token, Signer signer) throws Exception {
        byte[] bytes = body.toString().getBytes("UTF-8");
        String[] signature = signer == null ? null : signer.sign("POST", path, bytes);
        HttpURLConnection connection = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        try {
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(15_000);
            connection.setDoOutput(true);
            connection.setUseCaches(false);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "testeloper-sdk/" + Testeloper.VERSION);
            if (token != null) connection.setRequestProperty(TOKEN_HEADER, token);
            if (signature != null) {
                connection.setRequestProperty(SEQUENCE_HEADER, signature[0]);
                connection.setRequestProperty(SIGNATURE_HEADER, signature[1]);
            }
            OutputStream out = connection.getOutputStream();
            try {
                out.write(bytes);
            } finally {
                out.close();
            }
            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
            JSONObject json = null;
            if (stream != null) {
                try {
                    String text = Text.read(stream);
                    if (!text.trim().isEmpty()) json = new JSONObject(text);
                } catch (Exception ignored) {
                    // Not JSON (a proxy's error page): the status code is what matters.
                } finally {
                    stream.close();
                }
            }
            return new Response(code, json);
        } finally {
            connection.disconnect();
        }
    }
}
