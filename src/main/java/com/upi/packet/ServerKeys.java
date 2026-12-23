package com.upi.packet;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;

/**
 * The server's RSA key pair. It must survive a restart: a packet can travel between phones for hours before it
 * reaches a bridge, and a new key would make every packet still on the way unreadable.
 */
public final class ServerKeys {

    static final int KEY_ID_BYTES = 8;
    private static final int KEY_BITS = 2048;

    private final RSAPublicKey publicKey;
    private final PrivateKey privateKey;

    private ServerKeys(RSAPublicKey publicKey, PrivateKey privateKey) {
        this.publicKey = publicKey;
        this.privateKey = privateKey;
    }

    public static ServerKeys generate() {
        return fromPkcs8(newPkcs8Key());
    }

    /** @param base64 a PKCS#8 RSA private key, for hosts that inject secrets as environment variables */
    public static ServerKeys fromBase64(String base64) {
        return fromPkcs8(Base64.getMimeDecoder().decode(base64));
    }

    /** Reads the key from the file, or creates the file on the very first start. */
    public static ServerKeys loadOrCreate(Path file) throws IOException {
        if (Files.notExists(file)) {
            Files.createDirectories(file.toAbsolutePath().getParent());
            createIfAbsent(file, Base64.getEncoder().encodeToString(newPkcs8Key()));
        }
        return fromBase64(Files.readString(file).strip());
    }

    /**
     * Writes a temporary file first, so a crash half way cannot leave an empty key file behind. Then it links the
     * file under its real name, which fails if the name is taken. {@code Files.move} would not do: it checks and
     * renames in two steps, so two instances could both succeed and the second key would replace the first.
     *
     * @return false if another instance created the file first; that one stays
     */
    static boolean createIfAbsent(Path file, String content) throws IOException {
        Path temporary = createPrivateFile(file.toAbsolutePath().getParent());
        try {
            Files.writeString(temporary, content);
            Files.createLink(file, temporary);
            return true;
        } catch (FileAlreadyExistsException e) {
            return false;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public RSAPublicKey publicKey() {
        return publicKey;
    }

    PrivateKey privateKey() {
        return privateKey;
    }

    public String publicKeyBase64() {
        return Base64.getEncoder().encodeToString(publicKey.getEncoded());
    }

    /** Short name of this key. Each packet carries it, so an old packet gets a clear error after a key change. */
    public String keyId() {
        return HexFormat.of().formatHex(keyId(publicKey));
    }

    static byte[] keyId(RSAPublicKey key) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(key.getEncoded());
            return Arrays.copyOf(hash, KEY_ID_BYTES);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ServerKeys fromPkcs8(byte[] pkcs8) {
        try {
            KeyFactory rsa = KeyFactory.getInstance("RSA");
            RSAPrivateCrtKey privateKey = (RSAPrivateCrtKey) rsa.generatePrivate(new PKCS8EncodedKeySpec(pkcs8));
            if (privateKey.getModulus().bitLength() < KEY_BITS) {
                throw new IllegalArgumentException("The server key must have at least " + KEY_BITS + " bits");
            }
            RSAPublicKey publicKey = (RSAPublicKey) rsa.generatePublic(
                    new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
            return new ServerKeys(publicKey, privateKey);
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("The server key is not a PKCS#8 RSA private key", e);
        }
    }

    private static byte[] newPkcs8Key() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(KEY_BITS);
            return generator.generateKeyPair().getPrivate().getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Path createPrivateFile(Path folder) throws IOException {
        if (folder.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            return Files.createTempFile(folder, "server", ".key",
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        }
        return Files.createTempFile(folder, "server", ".key"); // Windows
    }
}
