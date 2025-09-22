package com.example.mas.tools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Shell命令执行工具服务
 * 提供安全的命令行执行功能，包含危险命令检测
 */
@Service
public class ShellToolService {

    private static final Logger log = LoggerFactory.getLogger(ShellToolService.class);

    private static final List<String> DANGEROUS_SUBSTRINGS = List.of(
            "rm -rf", "rm -r /", "rm -rf /", "sudo ", "mkfs", "dd if=", "chmod 777 -r /", "chown -r /",
            "shutdown", "reboot", "halt", "mkfs.", "mklabel", "fdisk", "kill -9 1", "systemctl stop", "/dev/"
    );

    /**
     * 检查命令是否为高风险命令
     */
    public static boolean isHighRisk(String command) {
        if (command == null) return false;
        final String c = command.toLowerCase(Locale.ROOT).trim();
        boolean pipeToSh = (c.contains("curl ") || c.contains("wget ")) && (c.contains("| sh") || c.contains("|sh"));
        boolean forkBomb = c.contains(":(){ :|:&; }:") || c.contains(":(){ :|:& };:");
        boolean substr = DANGEROUS_SUBSTRINGS.stream().anyMatch(c::contains);
        return pipeToSh || forkBomb || substr;
    }

    /**
     * 执行Shell命令
     */
    public String exec(String command) {
        boolean risk = isHighRisk(command);
        StringBuilder sb = new StringBuilder();
        if (risk) {
            sb.append("WARNING: high-risk command detected. Review before applying.\n");
        }
        ProcessBuilder pb;
        if (isWindows()) {
            pb = new ProcessBuilder("cmd", "/c", command);
        } else {
            pb = new ProcessBuilder("bash", "-lc", command);
        }
        pb.redirectErrorStream(true);
        try {
            Process p = pb.start();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }
            boolean exited = p.waitFor(60, TimeUnit.SECONDS);
            if (!exited) {
                p.destroyForcibly();
                sb.append("ERROR: Command timed out after ").append(Duration.ofSeconds(60)).append('\n');
            } else {
                sb.append("EXIT_CODE: ").append(p.exitValue()).append('\n');
            }
        } catch (IOException | InterruptedException e) {
            sb.append("ERROR: ").append(e.getMessage());
            Thread.currentThread().interrupt();
        }
        return sb.toString();
    }

    /**
     * 判断当前操作系统是否为Windows
     */
    private static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");
    }
}

