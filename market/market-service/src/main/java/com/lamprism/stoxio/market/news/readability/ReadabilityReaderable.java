package com.lamprism.stoxio.market.news.readability;

import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

public final class ReadabilityReaderable {

    private static final Pattern UNLIKELY_CANDIDATES = Pattern.compile(
            "-ad-|ai2html|banner|breadcrumbs|combx|comment|community|cover-wrap|disqus|extra|"
                    + "footer|gdpr|header|legends|menu|related|remark|replies|rss|shoutbox|sidebar|"
                    + "skyscraper|social|sponsor|supplemental|ad-break|agegate|pagination|pager|popup|"
                    + "yom-remote",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern OK_MAYBE_ITS_A_CANDIDATE = Pattern.compile(
            "and|article|body|column|content|main|mathjax|shadow",
            Pattern.CASE_INSENSITIVE
    );

    private ReadabilityReaderable() {
    }

    public static boolean isProbablyReaderable(Document doc) {
        return isProbablyReaderable(doc, new Options());
    }

    public static boolean isProbablyReaderable(Document doc, Options options) {
        Set<Element> nodes = doc.select("p, pre, article").stream()
                .collect(Collectors.toSet());

        Set<Element> brNodes = doc.select("div > br").stream()
                .map(Element::parent)
                .collect(Collectors.toSet());
        nodes.addAll(brNodes);

        double score = 0;
        for (Element node : nodes) {
            if (!isNodeVisible(node)) {
                continue;
            }

            String matchString = node.className() + " " + node.id();
            if (UNLIKELY_CANDIDATES.matcher(matchString).find()
                    && !OK_MAYBE_ITS_A_CANDIDATE.matcher(matchString).find()) {
                continue;
            }

            if (node.is("li p")) {
                continue;
            }

            String textContent = node.text().trim();
            if (textContent.length() < options.minContentLength) {
                continue;
            }

            score += Math.sqrt(textContent.length() - options.minContentLength);
            if (score > options.minScore) {
                return true;
            }
        }

        if (score <= 0) {
            int totalTextLength = doc.select("p, article, div.article-content, main").stream()
                    .mapToInt(el -> el.text().trim().length())
                    .sum();
            if (totalTextLength > options.minScore * 10) {
                return true;
            }
        }

        return false;
    }

    private static boolean isNodeVisible(Element node) {
        String display = node.attr("display");
        if ("none".equals(display)) {
            return false;
        }
        if (node.hasAttr("hidden")) {
            return false;
        }
        String ariaHidden = node.attr("aria-hidden");
        if ("true".equals(ariaHidden)
                && !node.className().contains("fallback-image")) {
            return false;
        }
        return true;
    }

    public static class Options {
        private int minScore = 20;
        private int minContentLength = 80;

        public Options() {
        }

        public Options(int minScore, int minContentLength) {
            this.minScore = minScore;
            this.minContentLength = minContentLength;
        }

        public int getMinScore() {
            return minScore;
        }

        public void setMinScore(int minScore) {
            this.minScore = minScore;
        }

        public int getMinContentLength() {
            return minContentLength;
        }

        public void setMinContentLength(int minContentLength) {
            this.minContentLength = minContentLength;
        }
    }
}
