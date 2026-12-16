package com.yelora.testeloper.sdk;

import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * What gets signed: {@code "sequence\nMETHOD\npath\nbase64(sha256(body))"}. The server rebuilds it from the bytes it
 * received, so a changed body, path or sequence number breaks the signature (API: AttestedKeys.VerifySignedRequest).
 */
final class RequestSigning {
    interface Base64Encoder {
        String encode(byte[] bytes);
    }

    private static final Charset UTF8 = Charset.forName("UTF-8");

    private RequestSigning() {
    }

    static byte[] message(long sequence, String method, String path, byte[] body, Base64Encoder base64) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(body);
            return (sequence + "\n" + method + "\n" + path + "\n" + base64.encode(hash)).getBytes(UTF8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
