package com.lamprism.stoxio.network.tls;

import org.bouncycastle.tls.ClientHello;
import org.bouncycastle.tls.CompressionMethod;
import org.bouncycastle.tls.ExtensionType;
import org.bouncycastle.tls.HandshakeType;
import org.bouncycastle.tls.TlsClientProtocol;
import org.bouncycastle.tls.TlsHandshakeHash;
import org.bouncycastle.tls.TlsProtocol;
import org.bouncycastle.tls.TlsUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

/**
 * BC client protocol that writes ClientHello extensions with Chrome-compatible GREASE behavior.
 * <p>
 * The BC encoder reorders zero-length extensions first. This subclass reuses BC's ClientHello state
 * and handshake transcript, and only rewrites the final wire encoding. PSK binders are intentionally
 * unsupported because the Chrome profile does not configure pre-shared keys.
 *
 * @author RollW
 */
public final class ChromeTlsClientProtocol extends TlsClientProtocol {

    private static final Field FIELD_CLIENT_HELLO = findField(
            TlsClientProtocol.class, "clientHello");
    private static final Field FIELD_CLIENT_BINDERS = findField(
            TlsClientProtocol.class, "clientBinders");
    private static final Field FIELD_HANDSHAKE_HASH = findField(
            TlsProtocol.class, "handshakeHash");
    private static final Class<?> HANDSHAKE_OUTPUT_CLASS = loadHandshakeOutputClass();
    private static final Constructor<?> HANDSHAKE_OUTPUT_CONSTRUCTOR = findConstructor(
            HANDSHAKE_OUTPUT_CLASS, short.class);
    private static final Method PREPARE_CLIENT_HELLO = findMethod(
            HANDSHAKE_OUTPUT_CLASS, "prepareClientHello", TlsHandshakeHash.class, int.class);
    private static final Method SEND_CLIENT_HELLO = findMethod(
            HANDSHAKE_OUTPUT_CLASS, "sendClientHello", TlsClientProtocol.class,
            TlsHandshakeHash.class, int.class);

    private final ChromeTlsProfile profile;
    private final int[] extensionOrder;
    private final Random extensionRandom = ThreadLocalRandom.current();
    private final Map<Integer, Integer> extensionPriorities = new HashMap<>();
    private boolean initialClientHello = true;

    public ChromeTlsClientProtocol(
            InputStream input,
            OutputStream output,
            ChromeTlsProfile profile) {
        super(input, output);
        this.profile = profile;
        this.extensionOrder = profile.extensionOrder();
        initializeExtensionPriorities();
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
        writeOrderedExtensions(output, hello.getExtensions(), hello);

        int bindersSize = hello.getBindersSize();
        invoke(PREPARE_CLIENT_HELLO, message, handshakeHash, bindersSize);
        invoke(SEND_CLIENT_HELLO, message, this, handshakeHash, bindersSize);
    }

    private void writeOrderedExtensions(
            OutputStream output,
            Hashtable extensions,
            ClientHello hello) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] firstGrease = (byte[]) extensions.get(profile.greaseExtension1());
        if (firstGrease != null) {
            writeExtension(buffer, profile.greaseExtension1(), 0, new byte[0]);
        }

        boolean lastWasEmpty = false;
        for (Integer extensionType : orderedExtensionTypes(extensions)) {
            byte[] data = (byte[]) extensions.get(extensionType);
            if (data == null) {
                continue;
            }
            if (extensionType.intValue() == ExtensionType.key_share && initialClientHello) {
                data = prependGreaseKeyShare(data, profile.greaseGroup());
            }
            if (extensionType.intValue() == ExtensionType.supported_versions) {
                data = prependGreaseSupportedVersion(data, profile.greaseVersion());
            }
            if (extensionType.intValue() == ExtensionType.signature_algorithms) {
                data = prependSignatureAlgorithms(data, profile.wireOnlySignatureSchemes());
                if (profile.greaseSignatureAlgorithmsEnabled()) {
                    data = prependGreaseSignatureAlgorithm(data, profile.greaseSignatureAlgorithm());
                }
            }
            writeExtension(buffer, extensionType, data.length, data);
            lastWasEmpty = data.length == 0;
        }

        byte[] secondGrease = (byte[]) extensions.get(profile.greaseExtension2());
        if (secondGrease != null) {
            writeExtension(buffer, profile.greaseExtension2(), 1, new byte[]{0});
            lastWasEmpty = false;
        }

        byte[] pskData = (byte[]) extensions.get(ExtensionType.pre_shared_key);
        int paddingLength = initialClientHello && secondGrease == null && lastWasEmpty ? 1 : 0;
        if (initialClientHello) {
            int pskLength = pskData == null ? 0 : 4 + pskData.length;
            int messageLength = clientHelloLength(
                    hello,
                    buffer.size() + paddingLength + pskLength + (paddingLength == 0 ? 0 : 4));
            int sizePaddingLength = clientHelloPaddingLength(
                    messageLength - (paddingLength == 0 ? 0 : 5));
            if (sizePaddingLength > 0) {
                paddingLength = sizePaddingLength;
            }
        }
        if (paddingLength > 0) {
            writeExtension(buffer, ExtensionType.padding, paddingLength, new byte[paddingLength]);
        }

        if (pskData != null) {
            writeExtension(buffer, ExtensionType.pre_shared_key, pskData.length, pskData);
        }

        TlsUtils.checkUint16(buffer.size());
        TlsUtils.writeUint16(buffer.size(), output);
        output.write(buffer.toByteArray());
        initialClientHello = false;
    }

    private List<Integer> orderedExtensionTypes(Hashtable extensions) {
        List<Integer> types = new ArrayList<>();
        for (Object key : extensions.keySet()) {
            Integer extensionType = (Integer) key;
            if (isManagedExtension(extensionType)) {
                continue;
            }
            extensionPriorities.computeIfAbsent(extensionType, ignored -> extensionRandom.nextInt());
            types.add(extensionType);
        }
        types.sort((left, right) -> {
            int priorityComparison = Integer.compare(
                    extensionPriorities.get(left),
                    extensionPriorities.get(right));
            if (priorityComparison != 0) {
                return priorityComparison;
            }
            return Integer.compare(left, right);
        });
        return types;
    }

    private void initializeExtensionPriorities() {
        List<Integer> knownExtensions = new ArrayList<>();
        for (int extensionType : extensionOrder) {
            Integer boxedType = Integer.valueOf(extensionType);
            if (!isManagedExtension(boxedType)) {
                knownExtensions.add(boxedType);
            }
        }
        Collections.shuffle(knownExtensions, extensionRandom);
        for (int index = 0; index < knownExtensions.size(); index++) {
            extensionPriorities.put(knownExtensions.get(index), index);
        }
    }

    private boolean isManagedExtension(Integer extensionType) {
        int type = extensionType.intValue();
        return type == profile.greaseExtension1()
                || type == profile.greaseExtension2()
                || type == ExtensionType.padding
                || type == ExtensionType.pre_shared_key;
    }

    static byte[] prependGreaseKeyShare(byte[] extensionData, int greaseGroup) throws IOException {
        if (extensionData.length < 2) {
            return extensionData;
        }
        int sharesLength = readUint16(extensionData, 0);
        if (sharesLength == 0 || sharesLength != extensionData.length - 2) {
            throw new IOException("Invalid TLS key_share extension length");
        }
        int updatedLength = sharesLength + GREASE_KEY_SHARE_LENGTH;
        TlsUtils.checkUint16(updatedLength);
        ByteArrayOutputStream result = new ByteArrayOutputStream(extensionData.length + GREASE_KEY_SHARE_LENGTH);
        TlsUtils.writeUint16(updatedLength, result);
        TlsUtils.writeUint16(greaseGroup, result);
        TlsUtils.writeUint16(1, result);
        result.write(0);
        result.write(extensionData, 2, extensionData.length - 2);
        return result.toByteArray();
    }

    static byte[] prependGreaseSupportedVersion(byte[] extensionData, int greaseVersion)
            throws IOException {
        if (extensionData.length < 1) {
            throw new IOException("Invalid TLS supported_versions extension length");
        }
        int versionsLength = extensionData[0] & 0xFF;
        if (versionsLength != extensionData.length - 1 || (versionsLength & 1) != 0) {
            throw new IOException("Invalid TLS supported_versions extension data");
        }
        for (int offset = 1; offset < extensionData.length; offset += 2) {
            if (readUint16(extensionData, offset) == greaseVersion) {
                return extensionData;
            }
        }
        int updatedLength = versionsLength + GREASE_VERSION_LENGTH;
        if (updatedLength > 0xFF) {
            throw new IOException("TLS supported_versions extension is too large");
        }
        byte[] result = new byte[extensionData.length + GREASE_VERSION_LENGTH];
        result[0] = (byte) updatedLength;
        result[1] = (byte) (greaseVersion >>> 8);
        result[2] = (byte) greaseVersion;
        System.arraycopy(extensionData, 1, result, 3, versionsLength);
        return result;
    }

    static byte[] prependGreaseSignatureAlgorithm(byte[] extensionData, int greaseSignatureAlgorithm)
            throws IOException {
        return prependSignatureAlgorithms(extensionData, new int[]{greaseSignatureAlgorithm});
    }

    static byte[] prependSignatureAlgorithms(byte[] extensionData, int[] signatureAlgorithms)
            throws IOException {
        if (extensionData.length < 2) {
            throw new IOException("Invalid TLS signature_algorithms extension length");
        }
        int algorithmsLength = readUint16(extensionData, 0);
        if (algorithmsLength != extensionData.length - 2 || (algorithmsLength & 1) != 0) {
            throw new IOException("Invalid TLS signature_algorithms extension data");
        }
        int prefixLength = 0;
        for (int signatureAlgorithm : signatureAlgorithms) {
            TlsUtils.checkUint16(signatureAlgorithm);
            boolean present = false;
            for (int offset = 2; offset < extensionData.length; offset += 2) {
                if (readUint16(extensionData, offset) == signatureAlgorithm) {
                    present = true;
                    break;
                }
            }
            if (!present) {
                prefixLength += 2;
            }
        }
        if (prefixLength == 0) {
            return extensionData;
        }
        int updatedLength = algorithmsLength + prefixLength;
        TlsUtils.checkUint16(updatedLength);
        byte[] result = new byte[extensionData.length + prefixLength];
        result[0] = (byte) (updatedLength >>> 8);
        result[1] = (byte) updatedLength;
        int resultOffset = 2;
        for (int signatureAlgorithm : signatureAlgorithms) {
            boolean present = false;
            for (int offset = 2; offset < extensionData.length; offset += 2) {
                if (readUint16(extensionData, offset) == signatureAlgorithm) {
                    present = true;
                    break;
                }
            }
            if (!present) {
                result[resultOffset++] = (byte) (signatureAlgorithm >>> 8);
                result[resultOffset++] = (byte) signatureAlgorithm;
            }
        }
        System.arraycopy(extensionData, 2, result, resultOffset, algorithmsLength);
        return result;
    }

    static int clientHelloPaddingLength(int messageLength) {
        if (messageLength <= 0xFF || messageLength >= 0x200) {
            return 0;
        }
        int paddingLength = 0x200 - messageLength - TLS_EXTENSION_HEADER_LENGTH;
        return Math.max(1, paddingLength);
    }

    private static int clientHelloLength(ClientHello hello, int extensionLength) {
        return HANDSHAKE_HEADER_LENGTH
                + 2
                + hello.getRandom().length
                + 1
                + hello.getSessionID().length
                + 2
                + (2 * hello.getCipherSuites().length)
                + 2
                + 2
                + extensionLength;
    }

    private static int readUint16(byte[] data, int offset) {
        return ((data[offset] & 0xFF) << 8) | (data[offset + 1] & 0xFF);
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

    private static final int HANDSHAKE_HEADER_LENGTH = 4;
    private static final int TLS_EXTENSION_HEADER_LENGTH = 4;
    private static final int GREASE_KEY_SHARE_LENGTH = 5;
    private static final int GREASE_VERSION_LENGTH = 2;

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
