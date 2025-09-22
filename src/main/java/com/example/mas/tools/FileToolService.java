package com.example.mas.tools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Comparator;
import java.util.stream.Collectors;

/**
 * 文件操作工具服务
 * 提供安全的文件系统操作功能，包括文件读取、写入和目录列表
 */
@Service
public class FileToolService {

    private static final Logger log = LoggerFactory.getLogger(FileToolService.class);

    @Value("${tools.fs.root:}")
    private String configuredRoot;

    @Value("${tools.fs.allowWrite:true}")
    private boolean allowWrite;

    /**
     * 获取根目录路径
     */
    private Path root() {
        Path root = (configuredRoot == null || configuredRoot.isBlank())
                ? Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize()
                : Paths.get(configuredRoot).toAbsolutePath().normalize();
        return root;
    }

    /**
     * 安全地解析相对路径，防止目录遍历攻击
     */
    private Path resolveSafe(String relativePath) throws IOException {
        Path base = root();
        Path resolved = base.resolve(relativePath).normalize();
        if (!resolved.startsWith(base)) {
            throw new IOException("Access outside of root is not allowed: " + relativePath);
        }
        return resolved;
    }

    /**
     * 列出指定目录下的文件和子目录
     */
    public String list(String relativePath) {
        try {
            Path p = resolveSafe(relativePath == null || relativePath.isBlank() ? "." : relativePath);
            if (Files.isDirectory(p)) {
                try (var s = Files.list(p)) {
                    return s.sorted(Comparator.comparing(Path::getFileName))
                            .map(path -> (Files.isDirectory(path) ? "[D] " : "[F] ") + path.getFileName())
                            .collect(Collectors.joining("\n"));
                }
            }
            return "Not a directory: " + p;
        } catch (Exception e) {
            log.warn("list error", e);
            return "ERROR: " + e.getMessage();
        }
    }

    /**
     * 读取指定文件的内容
     */
    public String read(String relativePath) {
        try {
            Path p = resolveSafe(relativePath);
            if (!Files.exists(p)) {
                return "ERROR: File not found: " + p.getFileName();
            }
            if (Files.size(p) > 1024 * 1024 * 2) { // 2 MB safety
                return "ERROR: File too large (>2MB): " + p.getFileName();
            }
            return Files.readString(p, StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.warn("read error", e);
            return "ERROR: " + e.getMessage();
        }
    }

    /**
     * 向指定文件写入内容
     */
    public String write(String relativePath, String content, boolean append) {
        if (!allowWrite) {
            return "ERROR: Write operations are disabled";
        }
        try {
            Path p = resolveSafe(relativePath);
            if (p.getParent() != null) {
                Files.createDirectories(p.getParent());
            }
            if (append && Files.exists(p)) {
                Files.writeString(p, content, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            } else {
                Files.writeString(p, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            }
            return "OK: Wrote " + content.length() + " bytes to " + p.getFileName();
        } catch (Exception e) {
            log.warn("write error", e);
            return "ERROR: " + e.getMessage();
        }
    }
}

