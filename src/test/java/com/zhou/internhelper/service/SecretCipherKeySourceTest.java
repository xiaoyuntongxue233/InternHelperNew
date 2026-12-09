package com.zhou.internhelper.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

/**
 * U-03：密钥解析契约。
 * - 环境变量优先，完全不碰密钥文件；
 * - 首次启动自动生成密钥文件（保留）；
 * - 已有密钥文件可读时复用；
 * - 目录不可写 / 文件为空时 fail-fast，不再静默退回弱密钥。
 */
class SecretCipherKeySourceTest {

    @Test
    void 环境变量优先且不生成文件(@TempDir Path dir) {
        byte[] key = SecretCipher.resolveKey("env-secret", dir);
        assertArrayEquals("env-secret".getBytes(StandardCharsets.UTF_8), key);
        assertFalse(Files.exists(dir.resolve("secret.key")), "环境变量模式不应触碰密钥文件");
    }

    @Test
    void 首次启动自动生成密钥文件(@TempDir Path dir) throws Exception {
        byte[] first = SecretCipher.resolveKey(null, dir);
        Path file = dir.resolve("secret.key");
        assertTrue(Files.exists(file), "首次启动应自动生成密钥文件");

        byte[] second = SecretCipher.resolveKey(null, dir);
        assertArrayEquals(first, second, "已有密钥文件应被复用，保证加密数据可解密");
        assertArrayEquals(first, Base64.getDecoder().decode(Files.readString(file).trim()));
    }

    @Test
    void 密钥文件为空时启动失败(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("secret.key");
        Files.writeString(file, "   ");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> SecretCipher.resolveKey(null, dir));
        assertTrue(ex.getMessage().contains("INTERNHELPER_SECRET_KEY"));
        assertTrue(ex.getMessage().contains("内容为空"));
    }

    @Test
    void 目录不可写时启动失败而非降级(@TempDir Path dir) throws Exception {
        // 在密钥目录位置放一个普通文件，使 createDirectories 失败
        Path blocked = dir.resolve("not-a-dir");
        Files.writeString(blocked, "x");
        Path keyDir = blocked.resolve(".internhelper");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> SecretCipher.resolveKey(null, keyDir));
        assertTrue(ex.getMessage().contains("无法初始化加密密钥"));
        assertFalse(ex.getMessage().contains("机器特征"), "提示中不应再出现降级到弱密钥的说法");
    }

    @Test
    void 新生成密钥可正常加解密(@TempDir Path dir) {
        SecretCipher cipher = new SecretCipher(SecretCipher.resolveKey(null, dir));
        String plain = "sk-generated-key-roundtrip";
        assertEquals(plain, cipher.decrypt(cipher.encrypt(plain)));
    }
}
