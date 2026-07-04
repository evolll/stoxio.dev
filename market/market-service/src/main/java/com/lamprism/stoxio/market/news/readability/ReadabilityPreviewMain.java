package com.lamprism.stoxio.market.news.readability;

import org.apache.commons.lang3.RandomStringUtils;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Small command-line entry point for manually previewing Readability extraction for a URL.
 *
 * @author RollW
 */
public final class ReadabilityPreviewMain {

    private static final String USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) " +
                    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/148.0.0.0 Safari/537.36";

    private ReadabilityPreviewMain() {
    }

    public static void main(String[] args) {

        //String url = "https://finance.sina.cn/2026-07-04/detail-inifrnzy3312936.d.html?vt=4&cid=76729&node_id=76729";
        String url = "https://news.qq.com/rain/a/20260704A04RBQ00";
        url = "https://m.21jingji.com/article/20260704/herald/14e97e4332848d1ff30686056e9c0094.html";
        url = "http://www.news.cn/money/20260701/f2de2fddb1e1485db33518d3a4bfeb1a/c.html";
        Path outputPath = Path.of("readability-preview-" + RandomStringUtils.randomAlphanumeric(16) + ".txt");

        try {
            String report = preview(url);
            Files.writeString(outputPath, report, StandardCharsets.UTF_8);
            System.out.println();
            System.out.println("Saved to: " + outputPath.toAbsolutePath().normalize());
        } catch (Exception e) {
            System.err.println("Failed to preview URL: " + e.getMessage());
            System.exit(2);
        }
    }

    private static String preview(String url) throws IOException {
        Document document = Jsoup.connect(url)
                .userAgent(USER_AGENT)
                .referrer(url)
                .timeout((int) Duration.ofSeconds(30).toMillis())
                .followRedirects(true)
                .get();

        boolean probablyReaderable = ReadabilityReaderable.isProbablyReaderable(document);
        ReadabilityResult result = new Readability(document).parse();
        String report = buildReport(url, probablyReaderable, result);
        System.out.println(report);
        return report;
    }

    private static String buildReport(String url, boolean probablyReaderable, ReadabilityResult result) {
        StringBuilder builder = new StringBuilder();
        appendLine(builder, "URL", url);
        appendLine(builder, "Readerable", Boolean.toString(probablyReaderable));

        if (result == null) {
            appendLine(builder, "Readability", "no article extracted");
            return builder.toString();
        }

        appendLine(builder, "Title", safe(result.getTitle()));
        appendLine(builder, "Byline", safe(result.getByline()));
        appendLine(builder, "Site", safe(result.getSiteName()));
        appendLine(builder, "Published", safe(result.getPublishedTime()));
        appendLine(builder, "Excerpt", safe(result.getExcerpt()));
        appendLine(builder, "Length", Integer.toString(result.getLength()));
        builder.append('\n');
        builder.append("Text Content:");
        builder.append('\n');
        builder.append(safe(result.getTextContent()));
        builder.append('\n');
        builder.append('\n');
        builder.append("Content HTML:");
        builder.append('\n');
        builder.append(safe(result.getContent()));
        builder.append('\n');
        return builder.toString();
    }

    private static void appendLine(StringBuilder builder, String label, String value) {
        builder.append(label);
        builder.append(": ");
        builder.append(value);
        builder.append('\n');
    }

    private static String safe(String value) {
        return value != null ? value : "";
    }
}
