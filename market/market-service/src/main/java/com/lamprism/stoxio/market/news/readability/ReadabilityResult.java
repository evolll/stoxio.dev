package com.lamprism.stoxio.market.news.readability;

import java.util.Objects;

public final class ReadabilityResult {
    private final String title;
    private final String byline;
    private final String dir;
    private final String lang;
    private final String content;
    private final String textContent;
    private final int length;
    private final String excerpt;
    private final String siteName;
    private final String publishedTime;

    public ReadabilityResult(
            String title,
            String byline,
            String dir,
            String lang,
            String content,
            String textContent,
            int length,
            String excerpt,
            String siteName,
            String publishedTime
    ) {
        this.title = title;
        this.byline = byline;
        this.dir = dir;
        this.lang = lang;
        this.content = Objects.requireNonNull(content);
        this.textContent = Objects.requireNonNull(textContent);
        this.length = length;
        this.excerpt = excerpt;
        this.siteName = siteName;
        this.publishedTime = publishedTime;
    }

    public String getTitle() {
        return title;
    }

    public String getByline() {
        return byline;
    }

    public String getDir() {
        return dir;
    }

    public String getLang() {
        return lang;
    }

    public String getContent() {
        return content;
    }

    public String getTextContent() {
        return textContent;
    }

    public int getLength() {
        return length;
    }

    public String getExcerpt() {
        return excerpt;
    }

    public String getSiteName() {
        return siteName;
    }

    public String getPublishedTime() {
        return publishedTime;
    }
}
