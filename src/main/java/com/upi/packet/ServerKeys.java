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

    public static ServerKeys fromBase64(String base64) {
        return fromPkcs8(Base64.getMimeDecoder().decode(base64));
    }

    public static ServerKeys loadOrCreate(Path file) throws IOException {
        if (Files.notExists(file)) {
            Files.createDirectories(file.toAbsolutePath().getParent());
            createIfAbsent(file, Base64.getEncoder().encodeToString(newPkcs8Key()));
        }
        return fromBase64(Files.readString(file).strip());
    }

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
        return Files.createTempFile(folder, "server", ".key");
    }
}
