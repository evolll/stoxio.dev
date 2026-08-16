package com.lamprism.stoxio.network.tls;

import org.bouncycastle.tls.ClientHello;
import org.bouncycastle.tls.CompressionMethod;
import org.bouncycastle.tls.ExtensionType;
import org.bouncycastle.tls.HandshakeType;
import org.bouncycastle.tls.TlsClientProtocol;
import org.bouncycastle.tls.TlsHandshakeHash;
import org.bouncycastle.tls.TlsUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.Set;

/**
 * BC client protocol that writes ClientHello extensions in an exact caller-provided order.
 * <p>
 * The BC encoder reorders zero-length extensions first, which changes the JA3/JA4 extension sequence.
 * This subclass reuses BC's ClientHello state and handshake transcript, and only rewrites the final
 * wire encoding. PSK binders are intentionally unsupported because the Chrome profile does not
 * configure pre-shared keys.
 *
 * @author RollW
 */
public final class ChromeTlsClientProtocol extends TlsClientProtocol {

    private static final Field FIELD_CLIENT_HELLO = findField(
            TlsClientProtocol.class, "clientHello");
    private static final Field FIELD_CLIENT_BINDERS = findField(
            TlsClientProtocol.class, "clientBinders");
    private static final Field FIELD_HANDSHAKE_HASH = findField(
            org.bouncycastle.tls.TlsProtocol.class, "handshakeHash");
    private static final Class<?> HANDSHAKE_OUTPUT_CLASS = loadHandshakeOutputClass();
    private static final Constructor<?> HANDSHAKE_OUTPUT_CONSTRUCTOR = findConstructor(
            HANDSHAKE_OUTPUT_CLASS, short.class);
    private static final Method PREPARE_CLIENT_HELLO = findMethod(
            HANDSHAKE_OUTPUT_CLASS, "prepareClientHello", TlsHandshakeHash.class, int.class);
    private static final Method SEND_CLIENT_HELLO = findMethod(
            HANDSHAKE_OUTPUT_CLASS, "sendClientHello", TlsClientProtocol.class,
            TlsHandshakeHash.class, int.class);

    private final int[] extensionOrder;

    public ChromeTlsClientProtocol(InputStream input, OutputStream output, int[] extensionOrder) {
        super(input, output);
        this.extensionOrder = extensionOrder;
    }

    @Override
    protected void sendClientHelloMessage() throws IOException {
        Object binders = fieldValue(FIELD_CLIENT_BINDERS, this);
        if (binders != null) {
            throw new IOException("PSK binders are not supported by the Chrome TLS profile");
        }
        ClientHello hello = (ClientHello) fieldValue(FIELD_CLIENT_HELLO, this);
        TlsHandshakeHash handshakeHash =
                (TlsHandshakeHash) fieldValue(FIELD_HANDSHAKE_HASH, this);
        Object message = newHandshakeOutput(HandshakeType.client_hello);
        ByteArrayOutputStream output = (ByteArrayOutputStream) message;
        TlsUtils.writeVersion(hello.getClientVersion(), output);
        output.write(hello.getRandom());
        TlsUtils.writeOpaque8(hello.getSessionID(), output);
        TlsUtils.writeUint16ArrayWithUint16Length(hello.getCipherSuites(), output);
        TlsUtils.writeUint8ArrayWithUint8Length(new short[]{CompressionMethod._null}, output);
        writeOrderedExtensions(output, hello.getExtensions());

        int bindersSize = hello.getBindersSize();
        invoke(PREPARE_CLIENT_HELLO, message, handshakeHash, bindersSize);
        invoke(SEND_CLIENT_HELLO, message, this, handshakeHash, bindersSize);
    }

    private void writeOrderedExtensions(OutputStream output, Hashtable extensions) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        Set<Integer> written = new HashSet<Integer>();

        for (int extensionType : extensionOrder) {
            if (extensionType == ExtensionType.pre_shared_key) {
                continue;
            }
            byte[] data = (byte[]) extensions.get(Integer.valueOf(extensionType));
            if (data == null) {
                continue;
            }
            written.add(Integer.valueOf(extensionType));
            writeExtension(buffer, extensionType, data.length, data);
        }

        for (Object key : extensions.keySet()) {
            Integer extensionType = (Integer) key;
            if (written.contains(extensionType) || extensionType.intValue() == ExtensionType.pre_shared_key) {
                continue;
            }
            byte[] data = (byte[]) extensions.get(extensionType);
            if (data == null) {
                continue;
            }
            writeExtension(buffer, extensionType, data.length, data);
        }

        byte[] pskData = (byte[]) extensions.get(ExtensionType.pre_shared_key);
        if (pskData != null) {
            writeExtension(buffer, ExtensionType.pre_shared_key, pskData.length, pskData);
        }

        TlsUtils.checkUint16(buffer.size());
        TlsUtils.writeUint16(buffer.size(), output);
        output.write(buffer.toByteArray());
    }

    private static void writeExtension(
            OutputStream output,
            int extensionType,
            int extensionDataLength,
            byte[] extensionData) throws IOException {
        TlsUtils.checkUint16(extensionType);
        TlsUtils.writeUint16(extensionType, output);
        TlsUtils.checkUint16(extensionDataLength);
        TlsUtils.writeUint16(extensionDataLength, output);
        output.write(extensionData);
    }

    private static Class<?> loadHandshakeOutputClass() {
        try {
            return Class.forName("org.bouncycastle.tls.HandshakeMessageOutput");
        } catch (ClassNotFoundException cause) {
            throw new ExceptionInInitializerError(cause);
        }
    }

    private static Method findMethod(Class<?> owner, String name, Class<?>... parameterTypes) {
        try {
            Method method = owner.getDeclaredMethod(name, parameterTypes);
            method.setAccessible(true);
            return method;
        } catch (NoSuchMethodException cause) {
            throw new ExceptionInInitializerError(cause);
        }
    }

    private static Constructor<?> findConstructor(Class<?> owner, Class<?>... parameterTypes) {
        try {
            Constructor<?> constructor = owner.getDeclaredConstructor(parameterTypes);
            constructor.setAccessible(true);
            return constructor;
        } catch (NoSuchMethodException cause) {
            throw new ExceptionInInitializerError(cause);
        }
    }

    private static Field findField(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException cause) {
            throw new ExceptionInInitializerError(cause);
        }
    }

    private static Object fieldValue(Field field, Object target) throws IOException {
        try {
            return field.get(target);
        } catch (IllegalAccessException cause) {
            throw new IOException("Unable to access BC TLS protocol state", cause);
        }
    }

    private static Object newHandshakeOutput(short handshakeType) throws IOException {
        try {
            return HANDSHAKE_OUTPUT_CONSTRUCTOR.newInstance(handshakeType);
        } catch (IllegalAccessException cause) {
            throw new IOException("Unable to access BC TLS handshake encoder", cause);
        } catch (InvocationTargetException cause) {
            Throwable inner = cause.getCause();
            if (inner instanceof IOException) {
                throw (IOException) inner;
            }
            throw new IOException("BC TLS handshake encoder failed", inner);
        } catch (InstantiationException cause) {
            throw new IOException("BC TLS handshake encoder failed", cause);
        }
    }

    private static Object invoke(Method method, Object target, Object... arguments) throws IOException {
        try {
            return method.invoke(target, arguments);
        } catch (IllegalAccessException cause) {
            throw new IOException("Unable to access BC TLS handshake encoder", cause);
        } catch (InvocationTargetException cause) {
            Throwable inner = cause.getCause();
            if (inner instanceof IOException) {
                throw (IOException) inner;
            }
            throw new IOException("BC TLS handshake encoder failed", inner);
        }
    }
}
