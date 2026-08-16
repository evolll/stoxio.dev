package com.lamprism.stoxio.network.tls;

import org.bouncycastle.tls.TlsClientProtocol;

import javax.net.ssl.HandshakeCompletedListener;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketException;
import java.nio.channels.SocketChannel;
import java.util.ArrayList;
import java.util.List;

/**
 * SSLSocket facade over a BouncyCastle blocking TLS protocol.
 * <p>
 * The raw socket keeps HC5's connect, timeout, and proxy tunnel behavior. Only the stream pair is
 * replaced by the negotiated TLS streams.
 *
 * @author RollW
 */
public final class BcTlsSSLSocket extends SSLSocket {

    private final Socket rawSocket;
    private final TlsClientProtocol tlsProtocol;
    private final ChromeTlsProfile profile;
    private final BcTlsSSLSession session;
    private final List<HandshakeCompletedListener> handshakeListeners = new ArrayList<>();
    private String[] enabledCipherSuites;
    private String[] enabledProtocols;
    private boolean useClientMode = true;
    private boolean closed;

    public BcTlsSSLSocket(
            Socket rawSocket,
            TlsClientProtocol tlsProtocol,
            ChromeTlsProfile profile,
            BcTlsSSLSession session) {
        super();
        this.rawSocket = rawSocket;
        this.tlsProtocol = tlsProtocol;
        this.profile = profile;
        this.session = session;
        this.enabledCipherSuites = profile.cipherSuiteNames();
        this.enabledProtocols = new String[]{"TLSv1.3", "TLSv1.2"};
    }

    @Override
    public InputStream getInputStream() throws IOException {
        return tlsProtocol.getInputStream();
    }

    @Override
    public OutputStream getOutputStream() throws IOException {
        return tlsProtocol.getOutputStream();
    }

    @Override
    public void close() throws IOException {
        if (closed) {
            return;
        }
        closed = true;
        try {
            tlsProtocol.close();
        } finally {
            rawSocket.close();
        }
    }

    @Override
    public boolean isClosed() {
        return closed || rawSocket.isClosed();
    }

    @Override
    public boolean isConnected() {
        return !isClosed() && rawSocket.isConnected() && tlsProtocol.isConnected();
    }

    @Override
    public boolean isInputShutdown() {
        return rawSocket.isInputShutdown();
    }

    @Override
    public boolean isOutputShutdown() {
        return rawSocket.isOutputShutdown();
    }

    @Override
    public void shutdownInput() throws IOException {
        rawSocket.shutdownInput();
    }

    @Override
    public void shutdownOutput() throws IOException {
        rawSocket.shutdownOutput();
    }

    @Override
    public SocketChannel getChannel() {
        return rawSocket.getChannel();
    }

    @Override
    public InetAddress getInetAddress() {
        return rawSocket.getInetAddress();
    }

    @Override
    public InetAddress getLocalAddress() {
        return rawSocket.getLocalAddress();
    }

    @Override
    public int getPort() {
        return rawSocket.getPort();
    }

    @Override
    public int getLocalPort() {
        return rawSocket.getLocalPort();
    }

    @Override
    public SocketAddress getRemoteSocketAddress() {
        return rawSocket.getRemoteSocketAddress();
    }

    @Override
    public SocketAddress getLocalSocketAddress() {
        return rawSocket.getLocalSocketAddress();
    }

    @Override
    public void setTcpNoDelay(boolean on) throws SocketException {
        rawSocket.setTcpNoDelay(on);
    }

    @Override
    public boolean getTcpNoDelay() throws SocketException {
        return rawSocket.getTcpNoDelay();
    }

    @Override
    public void setSoLinger(boolean on, int linger) throws SocketException {
        rawSocket.setSoLinger(on, linger);
    }

    @Override
    public int getSoLinger() throws SocketException {
        return rawSocket.getSoLinger();
    }

    @Override
    public void sendUrgentData(int data) throws IOException {
        rawSocket.sendUrgentData(data);
    }

    @Override
    public void setOOBInline(boolean on) throws SocketException {
        rawSocket.setOOBInline(on);
    }

    @Override
    public boolean getOOBInline() throws SocketException {
        return rawSocket.getOOBInline();
    }

    @Override
    public void setSoTimeout(int timeout) throws SocketException {
        rawSocket.setSoTimeout(timeout);
    }

    @Override
    public int getSoTimeout() throws SocketException {
        return rawSocket.getSoTimeout();
    }

    @Override
    public void setSendBufferSize(int size) throws SocketException {
        rawSocket.setSendBufferSize(size);
    }

    @Override
    public int getSendBufferSize() throws SocketException {
        return rawSocket.getSendBufferSize();
    }

    @Override
    public void setReceiveBufferSize(int size) throws SocketException {
        rawSocket.setReceiveBufferSize(size);
    }

    @Override
    public int getReceiveBufferSize() throws SocketException {
        return rawSocket.getReceiveBufferSize();
    }

    @Override
    public void setKeepAlive(boolean on) throws SocketException {
        rawSocket.setKeepAlive(on);
    }

    @Override
    public boolean getKeepAlive() throws SocketException {
        return rawSocket.getKeepAlive();
    }

    @Override
    public void setTrafficClass(int trafficClass) throws SocketException {
        rawSocket.setTrafficClass(trafficClass);
    }

    @Override
    public int getTrafficClass() throws SocketException {
        return rawSocket.getTrafficClass();
    }

    @Override
    public void setReuseAddress(boolean on) throws SocketException {
        rawSocket.setReuseAddress(on);
    }

    @Override
    public boolean getReuseAddress() throws SocketException {
        return rawSocket.getReuseAddress();
    }

    @Override
    public String[] getSupportedCipherSuites() {
        return profile.cipherSuiteNames();
    }

    @Override
    public String[] getEnabledCipherSuites() {
        return enabledCipherSuites.clone();
    }

    @Override
    public void setEnabledCipherSuites(String[] suites) {
        this.enabledCipherSuites = suites.clone();
    }

    @Override
    public String[] getSupportedProtocols() {
        return new String[]{"TLSv1.3", "TLSv1.2"};
    }

    @Override
    public String[] getEnabledProtocols() {
        return enabledProtocols.clone();
    }

    @Override
    public void setEnabledProtocols(String[] protocols) {
        this.enabledProtocols = protocols.clone();
    }

    @Override
    public SSLSession getSession() {
        return session;
    }

    @Override
    public void addHandshakeCompletedListener(HandshakeCompletedListener listener) {
        handshakeListeners.add(listener);
    }

    @Override
    public void removeHandshakeCompletedListener(HandshakeCompletedListener listener) {
        handshakeListeners.remove(listener);
    }

    @Override
    public void startHandshake() {
        // The strategy performs the blocking handshake before returning this socket.
    }

    @Override
    public void setUseClientMode(boolean mode) {
        this.useClientMode = mode;
    }

    @Override
    public boolean getUseClientMode() {
        return useClientMode;
    }

    @Override
    public void setNeedClientAuth(boolean need) {
    }

    @Override
    public boolean getNeedClientAuth() {
        return false;
    }

    @Override
    public void setWantClientAuth(boolean want) {
    }

    @Override
    public boolean getWantClientAuth() {
        return false;
    }

    @Override
    public void setEnableSessionCreation(boolean flag) {
    }

    @Override
    public boolean getEnableSessionCreation() {
        return false;
    }

    @Override
    public String toString() {
        return "BcTlsSSLSocket[host=" + session.getPeerHost() + ", port=" + session.getPeerPort() + "]";
    }
}
