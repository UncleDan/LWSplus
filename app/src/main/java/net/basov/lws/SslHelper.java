/*
 * Copyright (C) 2017-2018 Mikhail Basov
 *
 * Licensed under the GNU General Public License v3
 */
package net.basov.lws;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.math.BigInteger;
import java.net.InetAddress;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Calendar;
import java.util.Date;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLServerSocketFactory;

/**
 * Generates (once) and persists a self-signed RSA certificate in a BKS keystore
 * stored in the app's private filesDir.  On subsequent starts the existing keystore
 * is reused so the certificate fingerprint stays stable across restarts.
 *
 * Certificate generation uses only the Java standard library (java.security / javax.net.ssl)
 * plus the Bouncy Castle provider that is bundled with Android since API 1.
 * No external dependencies are required.
 *
 * The certificate is intentionally self-signed.  Clients (browsers) will show a
 * "Your connection is not private" warning; the user must manually accept the
 * security exception once per device/browser.
 */
class SslHelper {

    private static final String TAG = Constants.LOG_TAG;
    private static final String KEY_ALIAS = "lws";
    private static final int KEY_SIZE = 2048;
    // Certificate validity: 10 years
    private static final int VALIDITY_YEARS = 10;

    /**
     * Returns an SSLServerSocket bound to {@code ipAddress:port},
     * creating or loading the self-signed keystore as needed.
     *
     * @throws Exception if key generation or socket creation fails
     */
    static SSLServerSocket createServerSocket(
            Context context, String ipAddress, int port) throws Exception {

        KeyStore ks = loadOrCreateKeyStore(context);
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(
                KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(ks, Constants.KEYSTORE_PASSWORD.toCharArray());

        SSLContext sslCtx = SSLContext.getInstance("TLS");
        sslCtx.init(kmf.getKeyManagers(), null, null);

        SSLServerSocketFactory factory = sslCtx.getServerSocketFactory();
        SSLServerSocket socket = (SSLServerSocket) factory.createServerSocket(
                port, 0, InetAddress.getByName(ipAddress));

        // Restrict to TLS 1.2+ — TLS 1.0/1.1 are broken
        socket.setEnabledProtocols(new String[]{"TLSv1.2", "TLSv1.3"});
        return socket;
    }

    /**
     * Returns the SHA-256 fingerprint (colon-separated hex) of the stored
     * certificate, or an empty string if no keystore exists yet.
     * Useful for displaying to the user so they can verify the cert in the browser.
     */
    static String getCertificateFingerprint(Context context) {
        File ksFile = keystoreFile(context);
        if (!ksFile.exists()) return "";
        try {
            KeyStore ks = loadKeyStore(ksFile);
            X509Certificate cert = (X509Certificate) ks.getCertificate(KEY_ALIAS);
            if (cert == null) return "";
            byte[] digest = java.security.MessageDigest
                    .getInstance("SHA-256")
                    .digest(cert.getEncoded());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < digest.length; i++) {
                if (i > 0) sb.append(':');
                sb.append(String.format("%02X", digest[i] & 0xFF));
            }
            return sb.toString();
        } catch (Exception e) {
            Log.e(TAG, "fingerprint error: " + e.getMessage());
            return "";
        }
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    private static File keystoreFile(Context context) {
        return new File(context.getFilesDir(), Constants.KEYSTORE_FILENAME);
    }

    private static KeyStore loadOrCreateKeyStore(Context context) throws Exception {
        File ksFile = keystoreFile(context);
        if (ksFile.exists()) {
            try {
                return loadKeyStore(ksFile);
            } catch (Exception e) {
                Log.w(TAG, "Existing keystore corrupt, regenerating: " + e.getMessage());
                //noinspection ResultOfMethodCallIgnored
                ksFile.delete();
            }
        }
        return createAndSaveKeyStore(context, ksFile);
    }

    private static KeyStore loadKeyStore(File ksFile) throws Exception {
        KeyStore ks = KeyStore.getInstance("BKS");
        try (FileInputStream fis = new FileInputStream(ksFile)) {
            ks.load(fis, Constants.KEYSTORE_PASSWORD.toCharArray());
        }
        return ks;
    }

    /**
     * Generates a 2048-bit RSA key pair and a self-signed X.509 v1 certificate,
     * stores them in a new BKS keystore file, and returns the loaded KeyStore.
     *
     * The certificate is built using the BouncyCastle provider already present
     * on all Android versions (org.bouncycastle.*).
     */
    private static KeyStore createAndSaveKeyStore(Context context, File ksFile) throws Exception {
        Log.i(TAG, "Generating new self-signed certificate…");

        // 1. Generate RSA key pair
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(KEY_SIZE, new SecureRandom());
        KeyPair keyPair = kpg.generateKeyPair();

        // 2. Build a self-signed X.509 certificate using Bouncy Castle (bundled in Android)
        X509Certificate cert = generateSelfSignedCert(keyPair, context);

        // 3. Store in BKS keystore
        KeyStore ks = KeyStore.getInstance("BKS");
        ks.load(null, null);
        ks.setKeyEntry(
                KEY_ALIAS,
                keyPair.getPrivate(),
                Constants.KEYSTORE_PASSWORD.toCharArray(),
                new java.security.cert.Certificate[]{cert}
        );

        // 4. Persist to disk
        try (FileOutputStream fos = new FileOutputStream(ksFile)) {
            ks.store(fos, Constants.KEYSTORE_PASSWORD.toCharArray());
        }
        Log.i(TAG, "Keystore saved to " + ksFile.getAbsolutePath());
        return ks;
    }

    /**
     * Generates a self-signed X.509 certificate valid for {@link #VALIDITY_YEARS} years.
     *
     * We use the Bouncy Castle classes that have always been part of Android
     * (org.bouncycastle.x509 / org.bouncycastle.asn1) — no compile-time Bouncy Castle
     * dependency is needed; the classes are loaded reflectively so this compiles
     * cleanly even on environments where BC is not on the compile classpath.
     *
     * If the reflective path fails (unlikely on any real Android device) we fall
     * back to sun.security.x509 which is present on many JVM environments.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static X509Certificate generateSelfSignedCert(
            KeyPair keyPair, Context context) throws Exception {

        String dn = "CN=lWS-self-signed, O=lWS, OU=Android";

        Calendar cal = Calendar.getInstance();
        Date notBefore = cal.getTime();
        cal.add(Calendar.YEAR, VALIDITY_YEARS);
        Date notAfter = cal.getTime();

        BigInteger serial = BigInteger.valueOf(System.currentTimeMillis());

        // Try Bouncy Castle path (always present on Android)
        try {
            Class<?> x509v1Class = Class.forName(
                    "org.bouncycastle.x509.X509V1CertificateGenerator");
            Object gen = x509v1Class.newInstance();

            Class<?> x500NameClass = Class.forName("org.bouncycastle.asn1.x509.X509Name");
            Object x500Name = x500NameClass.getConstructor(String.class).newInstance(dn);

            x509v1Class.getMethod("setSerialNumber", BigInteger.class)
                    .invoke(gen, serial);
            x509v1Class.getMethod("setIssuerDN",
                    Class.forName("org.bouncycastle.asn1.x509.X509Principal"))
                    .invoke(gen, x500NameClass.getConstructor(String.class).newInstance(dn));
            x509v1Class.getMethod("setNotBefore", Date.class).invoke(gen, notBefore);
            x509v1Class.getMethod("setNotAfter", Date.class).invoke(gen, notAfter);
            x509v1Class.getMethod("setSubjectDN",
                    Class.forName("org.bouncycastle.asn1.x509.X509Principal"))
                    .invoke(gen, x500NameClass.getConstructor(String.class).newInstance(dn));
            x509v1Class.getMethod("setPublicKey",
                    java.security.PublicKey.class).invoke(gen, keyPair.getPublic());
            x509v1Class.getMethod("setSignatureAlgorithm", String.class)
                    .invoke(gen, "SHA256WithRSAEncryption");

            // generate() returns an X509Certificate
            return (X509Certificate) x509v1Class
                    .getMethod("generate", java.security.PrivateKey.class)
                    .invoke(gen, keyPair.getPrivate());

        } catch (Exception bcEx) {
            Log.w(TAG, "BC path failed, trying sun.security: " + bcEx.getMessage());
        }

        // Fallback: sun.security.x509 (available on most JVMs, including Android ART)
        try {
            Class<?> x509CertImplClass = Class.forName("sun.security.x509.X509CertImpl");
            Class<?> x509CertInfoClass = Class.forName("sun.security.x509.X509CertInfo");
            Class<?> x500NameClass    = Class.forName("sun.security.x509.X500Name");
            Class<?> certValidity     = Class.forName("sun.security.x509.CertificateValidity");
            Class<?> certSerialNum    = Class.forName("sun.security.x509.CertificateSerialNumber");
            Class<?> certAlgId        = Class.forName("sun.security.x509.CertificateAlgorithmId");
            Class<?> algIdClass       = Class.forName("sun.security.x509.AlgorithmId");
            Class<?> certSubjNameCl   = Class.forName("sun.security.x509.CertificateSubjectName");
            Class<?> certIssuerNameCl = Class.forName("sun.security.x509.CertificateIssuerName");
            Class<?> certPubKey       = Class.forName("sun.security.x509.CertificateX509Key");

            Object x500Name   = x500NameClass.getConstructor(String.class).newInstance(dn);
            Object validity   = certValidity.getConstructor(Date.class, Date.class)
                    .newInstance(notBefore, notAfter);
            Object serialNum  = certSerialNum.getConstructor(BigInteger.class)
                    .newInstance(serial);
            Object algId      = algIdClass
                    .getMethod("get", String.class).invoke(null, "SHA256WithRSA");
            Object certAlg    = certAlgId.getConstructor(
                    Class.forName("sun.security.x509.AlgorithmId")).newInstance(algId);

            Object info = x509CertInfoClass.newInstance();
            Class<?> certInfoClass = x509CertInfoClass;
            certInfoClass.getMethod("set", String.class, Object.class)
                    .invoke(info, "validity", validity);
            certInfoClass.getMethod("set", String.class, Object.class)
                    .invoke(info, "serialNumber", serialNum);
            certInfoClass.getMethod("set", String.class, Object.class)
                    .invoke(info, "subject",
                            certSubjNameCl.getConstructor(
                                    Class.forName("sun.security.x509.X500Name")).newInstance(x500Name));
            certInfoClass.getMethod("set", String.class, Object.class)
                    .invoke(info, "issuer",
                            certIssuerNameCl.getConstructor(
                                    Class.forName("sun.security.x509.X500Name")).newInstance(x500Name));
            certInfoClass.getMethod("set", String.class, Object.class)
                    .invoke(info, "key",
                            certPubKey.getConstructor(java.security.PublicKey.class)
                                    .newInstance(keyPair.getPublic()));
            certInfoClass.getMethod("set", String.class, Object.class)
                    .invoke(info, "algorithmID", certAlg);
            certInfoClass.getMethod("set", String.class, Object.class)
                    .invoke(info, "version",
                            Class.forName("sun.security.x509.CertificateVersion")
                                    .getConstructor(int.class).newInstance(2));

            Object cert = x509CertImplClass
                    .getConstructor(x509CertInfoClass).newInstance(info);
            x509CertImplClass.getMethod("sign",
                    java.security.PrivateKey.class, String.class)
                    .invoke(cert, keyPair.getPrivate(), "SHA256WithRSA");
            return (X509Certificate) cert;

        } catch (Exception sunEx) {
            throw new Exception("Cannot generate self-signed certificate: " + sunEx.getMessage(), sunEx);
        }
    }
}
