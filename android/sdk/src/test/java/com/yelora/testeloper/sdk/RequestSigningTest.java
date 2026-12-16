package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.util.Arrays;
import java.util.Base64;
import org.junit.Test;

public class RequestSigningTest {
    private final RequestSigning.Base64Encoder base64 = new RequestSigning.Base64Encoder() {
        @Override
        public String encode(byte[] bytes) {
            return Base64.getEncoder().encodeToString(bytes);
        }
    };

    @Test
    public void the_signed_text_is_what_the_server_rebuilds() throws Exception {
        // Same layout as the API's AttestedKeys.VerifySignedRequest and its tests' TestAttestation.Sign.
        byte[] body = "{\"versionCode\":1}".getBytes("UTF-8");
        String text = new String(RequestSigning.message(7, "POST", "/api/v1/sdk/events", body, base64), "UTF-8");
        assertEquals("7\nPOST\n/api/v1/sdk/events\nysmWXv68bcPt7xLWaXjWmfPbBR2yQgTTzPNsrhQ1jbk=", text);
    }

    @Test
    public void any_change_to_body_or_sequence_changes_the_signed_text() throws Exception {
        byte[] a = RequestSigning.message(1, "POST", "/p", "a".getBytes("UTF-8"), base64);
        byte[] b = RequestSigning.message(1, "POST", "/p", "b".getBytes("UTF-8"), base64);
        byte[] c = RequestSigning.message(2, "POST", "/p", "a".getBytes("UTF-8"), base64);
        assertFalse(Arrays.equals(a, b));
        assertFalse(Arrays.equals(a, c));
    }
}
