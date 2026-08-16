package com.lamprism.stoxio.network.tls;

import java.security.Principal;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSessionContext;

/**
 * Minimal SSLSession view over a BouncyCastle handshake.
 *
 * @author RollW
 */
public final class BcTlsSSLSession implements SSLSession {

    private final String host;
    private final int port;
    private final String protocol;
    private final String cipherSuite;
    private final X509Certificate[] peerCertificates;
    private final Map<String, Object> values = new LinkedHashMap<String, Object>();
    private final long creationTime = System.currentTimeMillis();

    public BcTlsSSLSession(
            String host,
            int port,
            String protocol,
            String cipherSuite,
            X509Certificate[] peerCertificates) {
        this.host = host;
        this.port = port;
        this.protocol = protocol;
        this.cipherSuite = cipherSuite;
        this.peerCertificates = peerCertificates.clone();
    }

    @Override
    public byte[] getId() {
        return host.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    @Override
    public SSLSessionContext getSessionContext() {
        return null;
    }

    @Override
    public long getCreationTime() {
        return creationTime;
    }

    @Override
    public long getLastAccessedTime() {
        return creationTime;
    }

    @Override
    public void invalidate() {
        values.clear();
    }

    @Override
    public boolean isValid() {
        return true;
    }

    @Override
    public void putValue(String name, Object value) {
        if (name == null) {
            throw new IllegalArgumentException("name must not be null");
        }
        values.put(name, value);
    }

    @Override
    public Object getValue(String name) {
        return values.get(name);
    }

    @Override
    public void removeValue(String name) {
        values.remove(name);
    }

    @Override
    public String[] getValueNames() {
        return values.keySet().toArray(new String[0]);
    }

    @Override
    public Certificate[] getPeerCertificates() throws SSLPeerUnverifiedException {
        if (peerCertificates.length == 0) {
            throw new SSLPeerUnverifiedException("No peer certificates were provided");
        }
        return peerCertificates.clone();
    }

    @Override
    public Certificate[] getLocalCertificates() {
        return new Certificate[0];
    }

    @Override
    public javax.security.cert.X509Certificate[] getPeerCertificateChain() throws SSLPeerUnverifiedException {
        try {
            javax.security.cert.X509Certificate[] chain =
                    new javax.security.cert.X509Certificate[peerCertificates.length];
            for (int i = 0; i < peerCertificates.length; i++) {
                chain[i] = javax.security.cert.X509Certificate.getInstance(peerCertificates[i].getEncoded());
            }
            return chain;
        } catch (Exception cause) {
            throw new SSLPeerUnverifiedException(cause.getMessage());
        }
    }

    @Override
    public Principal getPeerPrincipal() throws SSLPeerUnverifiedException {
        if (peerCertificates.length == 0) {
            throw new SSLPeerUnverifiedException("No peer certificates were provided");
        }
        return peerCertificates[0].getSubjectX500Principal();
    }

    @Override
    public Principal getLocalPrincipal() {
        return null;
    }

    @Override
    public String getCipherSuite() {
        return cipherSuite;
    }

    @Override
    public String getProtocol() {
        return protocol;
    }

    @Override
    public String getPeerHost() {
        return host;
    }

    @Override
    public int getPeerPort() {
        return port;
    }

    @Override
    public int getPacketBufferSize() {
        return 16709;
    }

    @Override
    public int getApplicationBufferSize() {
        return 16384;
    }
}
