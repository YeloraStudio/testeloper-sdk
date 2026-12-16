package com.yelora.testeloper.sdk;

import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.spec.ECGenParameterSpec;
import java.util.ArrayList;
import java.util.List;

/**
 * This install's signing key, kept in Android Keystore so it can never be read out of the phone. At pairing Android
 * attests it: the certificate chain carries the app's package name and signing certificate, written by the OS, so
 * the platform knows the key belongs to the real app on a real phone. Every report after that is signed with it.
 * Attestation needs Android 7 (API 24); below that, or where the phone cannot attest, the install pairs unattested.
 */
final class InstallKey {
    private static final String ALIAS = "com.yelora.testeloper.install";
    /** A throwaway key that only carries the presence proof (which app, signed by what); deleted right after. */
    private static final String PRESENCE_ALIAS = "com.yelora.testeloper.presence";

    private InstallKey() {
    }

    /** A fresh key for this pairing and its attestation chain (leaf first, base64 DER), or null if the phone cannot attest. */
    static List<String> create(byte[] challenge) {
        return attest(ALIAS, challenge);
    }

    /**
     * An attestation chain for a presence report: Android writes the app's package and signing certificates into it, so
     * the platform learns the build is the Play-signed one. The key is not kept. Null if the phone cannot attest.
     */
    static List<String> presence(byte[] challenge) {
        try {
            return attest(PRESENCE_ALIAS, challenge);
        } finally {
            delete(PRESENCE_ALIAS);
        }
    }

    private static List<String> attest(String alias, byte[] challenge) {
        if (Build.VERSION.SDK_INT < 24) return null;
        try {
            delete(alias);
            KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setAttestationChallenge(challenge)
                .build();
            KeyPairGenerator generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore");
            generator.initialize(spec);
            generator.generateKeyPair();
            Certificate[] chain = store().getCertificateChain(alias);
            if (chain == null || chain.length < 2) {
                delete(alias);
                return null;
            }
            List<String> encoded = new ArrayList<>();
            for (Certificate c : chain) encoded.add(Base64.encodeToString(c.getEncoded(), Base64.NO_WRAP));
            return encoded;
        } catch (Throwable t) {
            delete(alias);
            return null;
        }
    }

    static void delete() {
        delete(ALIAS);
    }

    private static void delete(String alias) {
        try {
            store().deleteEntry(alias);
        } catch (Throwable ignored) {
        }
    }

    /** Base64 DER ECDSA signature, or null when the key is gone (e.g. the user cleared the app's data). */
    static String sign(byte[] message) {
        try {
            Object key = store().getKey(ALIAS, null);
            if (!(key instanceof PrivateKey)) return null;
            Signature signature = Signature.getInstance("SHA256withECDSA");
            signature.initSign((PrivateKey) key);
            signature.update(message);
            return Base64.encodeToString(signature.sign(), Base64.NO_WRAP);
        } catch (Throwable t) {
            return null;
        }
    }

    private static KeyStore store() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        return store;
    }
}
