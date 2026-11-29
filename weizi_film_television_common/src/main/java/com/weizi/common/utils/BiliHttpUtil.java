package com.weizi.common.utils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import java.util.zip.GZIPInputStream;

/**
 * B站开放接口的 HTTP 访问工具。
 *
 * <p>为什么要单独写而不直接用 hutool / RestTemplate：
 * <b>B站的弹幕接口返回 raw deflate 压缩（无 zlib 头）</b>，
 * 大多数 HTTP 客户端只自动解压 gzip（Java HttpClient 对 gzip/deflate 都不自动解压），
 * 直接读响应体会得到一串乱码。这里统一处理三种情况：
 * 无压缩 / gzip / raw-deflate。
 *
 * <p>同时按B站的要求带上浏览器 UA 与 Referer，否则接口可能拒绝服务。
 *
 * <p>仅用于<b>单次、少量</b>的弹幕导入请求（用户在界面上点一次导入），
 * 不做任何批量抓取。
 */
public final class BiliHttpUtil {

    private BiliHttpUtil() {
    }

    /** 模拟普通浏览器，B站会校验 UA */
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36";

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /**
     * GET 一个B站接口并返回 UTF-8 文本（自动解压 gzip / raw deflate）。
     *
     * @throws IOException 网络/状态码异常（由调用方转为用户可读的提示）
     */
    public static String getString(String url) throws IOException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", USER_AGENT)
                .header("Referer", "https://www.bilibili.com/")
                .header("Accept", "*/*")
                .GET()
                .build();

        final HttpResponse<byte[]> resp;
        try {
            resp = CLIENT.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("请求被中断");
        }

        if (resp.statusCode() != 200) {
            throw new IOException("B站接口返回 HTTP " + resp.statusCode());
        }

        byte[] body = resp.body();
        String encoding = resp.headers()
                .firstValue("Content-Encoding")
                .orElse("")
                .toLowerCase();

        if (encoding.contains("gzip")) {
            body = gunzip(body);
        } else if (encoding.contains("deflate")) {
            body = rawInflate(body);
        }

        return new String(body, StandardCharsets.UTF_8);
    }

    private static byte[] gunzip(byte[] data) throws IOException {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(data))) {
            return in.readAllBytes();
        }
    }

    /**
     * 解压 raw deflate。
     *
     * <p>B站返回的 deflate <b>不带 zlib 头</b>（实测 content-encoding: deflate，
     * 用标准 InflaterInputStream 会报 "incorrect header check"），
     * 因此必须用 {@code new Inflater(true)} 的 nowrap 模式。
     * 若 raw 模式失败，再按标准 zlib deflate 兜底尝试一次。
     */
    private static byte[] rawInflate(byte[] data) throws IOException {
        // 先按 raw deflate（无 zlib 头）尝试
        try {
            Inflater raw = new Inflater(true);
            try (InflaterInputStream in =
                         new InflaterInputStream(new ByteArrayInputStream(data), raw)) {
                return in.readAllBytes();
            } finally {
                raw.end();
            }
        } catch (Exception rawFailed) {
            // 兜底：万一遇到的是标准 zlib deflate（带头）
            try {
                Inflater zlib = new Inflater();
                try (InflaterInputStream in =
                             new InflaterInputStream(new ByteArrayInputStream(data), zlib)) {
                    return in.readAllBytes();
                } finally {
                    zlib.end();
                }
            } catch (Exception zlibFailed) {
                throw new IOException("deflate 解压失败: raw="
                        + rawFailed.getMessage() + ", zlib=" + zlibFailed.getMessage());
            }
        }
    }
}
