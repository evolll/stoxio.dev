package com.lamprism.stoxio.market.news.readability;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.parser.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class Readability {

    private static final int FLAG_STRIP_UNLIKELYS = 0x1;
    private static final int FLAG_WEIGHT_CLASSES = 0x2;
    private static final int FLAG_CLEAN_CONDITIONALLY = 0x4;

    private static final int DEFAULT_MAX_ELEMS_TO_PARSE = 0;
    private static final int DEFAULT_N_TOP_CANDIDATES = 5;
    private static final int DEFAULT_CHAR_THRESHOLD = 300;

    private static final List<String> DEFAULT_TAGS_TO_SCORE = Arrays.asList(
            "SECTION", "H2", "H3", "H4", "H5", "H6", "P", "TD", "PRE"
    );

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

    private static final Pattern POSITIVE = Pattern.compile(
            "article|body|content|entry|hentry|h-entry|main|page|pagination|post|text|blog|story",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern NEGATIVE = Pattern.compile(
            "-ad-|hidden|^hid$| hid$| hid |^hid |banner|combx|comment|com-|contact|footer|gdpr|"
                    + "masthead|media|meta|outbrain|promo|related|scroll|share|shoutbox|sidebar|"
                    + "skyscraper|sponsor|shopping|tags|widget",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern EXTRANEOUS = Pattern.compile(
            "print|archive|comment|discuss|e-?mail|share|reply|all|login|sign|single|utility",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern BYLINE = Pattern.compile(
            "byline|author|dateline|writtenby|p-author",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern NORMALIZE = Pattern.compile("\\s{2,}");

    private static final Pattern VIDEOS = Pattern.compile(
            "//(www\\.)?((dailymotion|youtube|youtube-nocookie|player\\.vimeo|v\\.qq|"
                    + "bilibili|live\\.bilibili)\\.com|(archive|upload\\.wikimedia)\\.org|"
                    + "player\\.twitch\\.tv)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SHARE_ELEMENTS = Pattern.compile(
            "(\\b|_)(share|sharedaddy)(\\b|_)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern TOKENIZE = Pattern.compile("\\W+");

    private static final Pattern WHITESPACE = Pattern.compile("^\\s*$");

    private static final Pattern HAS_CONTENT = Pattern.compile("\\S$");

    private static final Pattern HASH_URL = Pattern.compile("^#.+");

    private static final Pattern SRCSET_URL = Pattern.compile(
            "(\\S+)(\\s+[\\d.]+[xw])?(\\s*(?:,|$))"
    );

    private static final Pattern B64_DATA_URL = Pattern.compile(
            "^data:\\s*([^\\s;,]+)\\s*;\\s*base64\\s*,", Pattern.CASE_INSENSITIVE
    );

    private static final Pattern COMMAS = Pattern.compile(
            "[\\u002C\\u060C\\uFE50\\uFE10\\uFE11\\u2E41\\u2E34\\u2E32\\uFF0C]"
    );

    private static final Pattern JSON_LD_ARTICLE_TYPES = Pattern.compile(
            "^Article|AdvertiserContentArticle|NewsArticle|AnalysisNewsArticle|"
                    + "AskPublicNewsArticle|BackgroundNewsArticle|OpinionNewsArticle|"
                    + "ReportageNewsArticle|ReviewNewsArticle|Report|SatiricalArticle|"
                    + "ScholarlyArticle|MedicalScholarlyArticle|SocialMediaPosting|"
                    + "BlogPosting|LiveBlogPosting|DiscussionForumPosting|TechArticle|"
                    + "APIReference$"
    );

    private static final Pattern AD_WORDS = Pattern.compile(
            "^(ad(vertising|vertisement)?|pub(licit\\u00E9)?|werb(ung)?|"
                    + "\\u5E7F\\u544A|\\u0420\\u0435\\u043A\\u043B\\u0430\\u043C\\u0430|Anuncio)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private static final Pattern LOADING_WORDS = Pattern.compile(
            "^((loading|\\u6B63\\u5728\\u52A0\\u8F7D|\\u52A0\\u8F7D\\u4E2D|\\u0417\\u0430\\u0433\\u0440\\u0443\\u0437\\u043A\\u0430|"
                    + "chargement|cargando)(\\u2026|\\.\\.\\.)?)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private static final List<String> UNLIKELY_ROLES = Arrays.asList(
            "menu", "menubar", "complementary", "navigation",
            "alert", "alertdialog", "dialog"
    );

    private static final Set<String> DIV_TO_P_ELEMS = new HashSet<>(Arrays.asList(
            "BLOCKQUOTE", "DL", "DIV", "IMG", "OL", "P", "PRE", "TABLE", "UL"
    ));

    private static final List<String> ALTER_TO_DIV_EXCEPTIONS = Arrays.asList(
            "DIV", "ARTICLE", "SECTION", "P", "OL", "UL"
    );

    private static final List<String> PRESENTATIONAL_ATTRIBUTES = Arrays.asList(
            "align", "background", "bgcolor", "border", "cellpadding", "cellspacing",
            "frame", "hspace", "rules", "style", "valign", "vspace"
    );

    private static final List<String> DEPRECATED_SIZE_ATTRIBUTE_ELEMS = Arrays.asList(
            "TABLE", "TH", "TD", "HR", "PRE"
    );

    private static final List<String> PHRASING_ELEMS = Arrays.asList(
            "ABBR", "AUDIO", "B", "BDO", "BR", "BUTTON", "CITE", "CODE", "DATA",
            "DATALIST", "DFN", "EM", "EMBED", "I", "IMG", "INPUT", "KBD", "LABEL",
            "MARK", "MATH", "METER", "NOSCRIPT", "OBJECT", "OUTPUT", "PROGRESS", "Q",
            "RUBY", "SAMP", "SCRIPT", "SELECT", "SMALL", "SPAN", "STRONG", "SUB",
            "SUP", "TEXTAREA", "TIME", "VAR", "WBR"
    );

    private static final List<String> CLASSES_TO_PRESERVE = Collections.singletonList("page");

    private static class ReadabilityData {
        double contentScore;
    }

    private static final Logger logger = LoggerFactory.getLogger(Readability.class);

    private final Document doc;
    private final int maxElemsToParse;
    private final int nbTopCandidates;
    private final int charThreshold;
    private final List<String> classesToPreserve;
    private final boolean keepClasses;
    private final boolean disableJSONLD;
    private final Pattern allowedVideoRegex;
    private final double linkDensityModifier;

    private final Map<Element, ReadabilityData> readabilityData = new HashMap<>();
    private final List<Attempt> attempts = new ArrayList<>();
    private final Map<String, Object> metadata = new HashMap<>();

    private String articleTitle;
    private String articleByline;
    private String articleDir;
    private String articleLang;
    private String articleSiteName;
    private int flags;

    public Readability(Document doc) {
        this(doc, new Options());
    }

    public Readability(Document doc, Options options) {
        this.doc = doc;
        this.maxElemsToParse = options.maxElemsToParse > 0
                ? options.maxElemsToParse
                : DEFAULT_MAX_ELEMS_TO_PARSE;
        this.nbTopCandidates = options.nbTopCandidates > 0
                ? options.nbTopCandidates
                : DEFAULT_N_TOP_CANDIDATES;
        this.charThreshold = options.charThreshold > 0
                ? options.charThreshold
                : DEFAULT_CHAR_THRESHOLD;
        this.classesToPreserve = new ArrayList<>(CLASSES_TO_PRESERVE);
        if (options.classesToPreserve != null) {
            this.classesToPreserve.addAll(options.classesToPreserve);
        }
        this.keepClasses = options.keepClasses;
        this.disableJSONLD = options.disableJSONLD;
        this.allowedVideoRegex = options.allowedVideoRegex != null
                ? Pattern.compile(options.allowedVideoRegex, Pattern.CASE_INSENSITIVE)
                : VIDEOS;
        this.linkDensityModifier = options.linkDensityModifier;
        this.flags = FLAG_STRIP_UNLIKELYS | FLAG_WEIGHT_CLASSES | FLAG_CLEAN_CONDITIONALLY;
    }

    @SuppressWarnings("unused")
    public static class Options {
        private int maxElemsToParse;
        private int nbTopCandidates;
        private int charThreshold;
        private List<String> classesToPreserve;
        private boolean keepClasses;
        private boolean disableJSONLD;
        private String allowedVideoRegex;
        private double linkDensityModifier;

        public Options() {
        }

        public Options maxElemsToParse(int maxElemsToParse) {
            this.maxElemsToParse = maxElemsToParse;
            return this;
        }

        public Options nbTopCandidates(int nbTopCandidates) {
            this.nbTopCandidates = nbTopCandidates;
            return this;
        }

        public Options charThreshold(int charThreshold) {
            this.charThreshold = charThreshold;
            return this;
        }

        public Options classesToPreserve(List<String> classesToPreserve) {
            this.classesToPreserve = classesToPreserve;
            return this;
        }

        public Options keepClasses(boolean keepClasses) {
            this.keepClasses = keepClasses;
            return this;
        }

        public Options disableJSONLD(boolean disableJSONLD) {
            this.disableJSONLD = disableJSONLD;
            return this;
        }

        public Options allowedVideoRegex(String allowedVideoRegex) {
            this.allowedVideoRegex = allowedVideoRegex;
            return this;
        }

        public Options linkDensityModifier(double linkDensityModifier) {
            this.linkDensityModifier = linkDensityModifier;
            return this;
        }
    }

    private static class Attempt {
        final Element articleContent;
        final int textLength;

        Attempt(Element articleContent, int textLength) {
            this.articleContent = articleContent;
            this.textLength = textLength;
        }
    }

    public ReadabilityResult parse() {
        if (maxElemsToParse > 0) {
            int numTags = doc.getElementsByTag("*").size();
            if (numTags > maxElemsToParse) {
                throw new IllegalStateException(
                        "Aborting parsing document; " + numTags + " elements found"
                );
            }
        }

        unwrapNoscriptImages(doc);

        Map<String, Object> jsonLd = disableJSONLD
                ? new HashMap<>()
                : getJSONLD(doc);

        removeScripts(doc);
        prepDocument();

        Map<String, Object> extractedMetadata = getArticleMetadata(jsonLd);
        metadata.putAll(extractedMetadata);
        if (extractedMetadata.containsKey("siteName")) {
            articleSiteName = (String) extractedMetadata.get("siteName");
        }
        articleTitle = (String) extractedMetadata.get("title");

        Element articleContent = grabArticle(null);
        if (articleContent == null) {
            return null;
        }

        logger.debug("Grabbed: {}", articleContent.html());
        postProcessContent(articleContent);

        if (!metadata.containsKey("excerpt") || metadata.get("excerpt") == null) {
            List<Element> paragraphs = articleContent.getElementsByTag("p");
            if (!paragraphs.isEmpty()) {
                metadata.put("excerpt", paragraphs.getFirst().text().trim());
            }
        }

        String textContent = articleContent.text();
        return new ReadabilityResult(
                articleTitle != null ? articleTitle : "",
                metadata.containsKey("byline") && metadata.get("byline") != null
                        ? (String) metadata.get("byline")
                        : (articleByline != null ? articleByline : ""),
                articleDir,
                articleLang,
                articleContent.html(),
                textContent,
                textContent.length(),
                metadata.containsKey("excerpt") ? (String) metadata.get("excerpt") : null,
                metadata.containsKey("siteName") ? (String) metadata.get("siteName") : articleSiteName,
                metadata.containsKey("publishedTime")
                        ? (String) metadata.get("publishedTime")
                        : null
        );
    }

    private void postProcessContent(Element articleContent) {
        fixRelativeUris(articleContent);
        simplifyNestedElements(articleContent);
        if (!keepClasses) {
            cleanClassesRecursive(articleContent);
        }
    }

    private void fixRelativeUris(Element articleContent) {
        String baseUri = doc.baseUri();
        String documentUri = doc.location();

        for (Element link : articleContent.getElementsByTag("a")) {
            String href = link.attr("href");
            if (href.isEmpty()) {
                continue;
            }
            if (href.startsWith("javascript:")) {
                if (link.childNodeSize() == 1
                        && link.childNode(0) instanceof TextNode) {
                    TextNode text = new TextNode(link.text());
                    link.replaceWith(text);
                } else {
                    Element container = new Element("span");
                    while (link.childNodeSize() > 0) {
                        container.appendChild(link.childNode(0));
                    }
                    link.replaceWith(container);
                }
            } else {
                String abs = toAbsoluteURI(href, baseUri, documentUri);
                if (!href.equals(abs)) {
                    link.attr("href", abs);
                }
            }
        }

        for (Element media : articleContent.getElementsByTag("img")) {
            String src = media.attr("src");
            if (!src.isEmpty()) {
                media.attr("src", toAbsoluteURI(src, baseUri, documentUri));
            }
            String srcset = media.attr("srcset");
            if (!srcset.isEmpty()) {
                media.attr("srcset", resolveSrcset(srcset, baseUri, documentUri));
            }
        }
    }

    private String toAbsoluteURI(String uri, String baseUri, String documentUri) {
        if (baseUri.equals(documentUri) && uri.startsWith("#")) {
            return uri;
        }
        try {
            Element link = Jsoup.parse(new Element("a").attr("href", uri).outerHtml(), baseUri)
                    .select("a").first();
            String resolved = link != null ? link.attr("abs:href") : "";
            if (!resolved.isEmpty()) {
                return resolved;
            }
            return uri;
        } catch (Exception e) {
            return uri;
        }
    }

    private String resolveSrcset(String srcset, String baseUri, String documentUri) {
        StringBuilder result = new StringBuilder();
        java.util.regex.Matcher m = SRCSET_URL.matcher(srcset);
        while (m.find()) {
            String url = m.group(1);
            String size = m.group(2) != null ? m.group(2) : "";
            String sep = m.group(3) != null ? m.group(3) : "";
            String resolved = toAbsoluteURI(url, baseUri, documentUri);
            result.append(resolved).append(size).append(sep);
        }
        return result.toString();
    }

    private void simplifyNestedElements(Element articleContent) {
        Node node = articleContent;
        while (node != null) {
            if (node instanceof Element el) {
                if (el.parent() != null
                        && (el.tagName().equals("DIV") || el.tagName().equals("SECTION"))
                        && !(el.id().startsWith("readability"))) {
                    if (isElementWithoutContent(el)) {
                        node = removeAndGetNext(node);
                        continue;
                    } else if (hasSingleTagInsideElement(el, "DIV")
                            || hasSingleTagInsideElement(el, "SECTION")) {
                        Element child = el.firstElementChild();
                        if (child == null) {
                            node = getNextNode(node);
                            continue;
                        }
                        for (Attribute attr : el.attributes().asList()) {
                            child.attr(attr.getKey(), attr.getValue());
                        }
                        el.replaceWith(child);
                        node = child;
                        continue;
                    }
                }
            }
            node = getNextNode(node);
        }
    }

    private String getArticleTitle() {
        String curTitle = "";
        String origTitle = "";
        try {
            curTitle = origTitle = doc.title().trim();
            if (curTitle.isEmpty()) {
                Element titleEl = doc.getElementsByTag("title").first();
                if (titleEl != null) {
                    curTitle = origTitle = titleEl.text().trim();
                }
            }
        } catch (Exception e) {
            // ignore
        }

        boolean titleHadHierarchicalSeparators = false;
        String titleSeparators = "|-–—\\\\/>»";

        if (Pattern.compile("\\s[" + titleSeparators + "]\\s").matcher(curTitle).find()) {
            titleHadHierarchicalSeparators =
                    Pattern.compile("\\s[\\\\/>»]\\s").matcher(curTitle).find();
            java.util.regex.Matcher allSep = Pattern.compile(
                    "\\s[" + titleSeparators + "]\\s", Pattern.CASE_INSENSITIVE
            ).matcher(origTitle);

            int lastIndex = -1;
            while (allSep.find()) {
                lastIndex = allSep.start();
            }
            if (lastIndex >= 0) {
                curTitle = origTitle.substring(0, lastIndex);
            }

            if (wordCount(curTitle) < 3) {
                curTitle = origTitle.replaceAll(
                        "^[^" + titleSeparators + "]*[" + titleSeparators + "]", ""
                );
            }
        } else if (curTitle.contains(": ")) {
            List<Element> headings = doc.select("h1, h2");
            String trimmedTitle = curTitle.trim();
            boolean match = false;
            for (Element heading : headings) {
                if (heading.text().trim().equals(trimmedTitle)) {
                    match = true;
                    break;
                }
            }
            if (!match) {
                curTitle = origTitle.substring(origTitle.lastIndexOf(":") + 1);
                if (wordCount(curTitle) < 3) {
                    curTitle = origTitle.substring(origTitle.indexOf(":") + 1);
                } else if (wordCount(origTitle.substring(0, origTitle.indexOf(":"))) > 5) {
                    curTitle = origTitle;
                }
            }
        } else if (curTitle.length() > 150 || curTitle.length() < 15) {
            Element heading = findFirstHeading(doc);
            if (heading != null) {
                curTitle = getInnerText(heading);
            }
        }

        curTitle = curTitle.trim().replaceAll("\\s{2,}", " ");
        int curTitleWordCount = wordCount(curTitle);
        if (curTitleWordCount <= 4
                && (!titleHadHierarchicalSeparators
                || curTitleWordCount != wordCount(
                origTitle.replaceAll("\\s[" + titleSeparators + "]\\s", "")
        ) - 1)) {
            curTitle = origTitle;
        }

        return curTitle;
    }

    private static int wordCount(String str) {
        return str.split("\\s+").length;
    }

    private static Element findFirstHeading(Document doc) {
        for (String tag : new String[]{"h1", "h2", "h3"}) {
            for (Element el : doc.getElementsByTag(tag)) {
                String text = el.text().trim();
                if (text.length() >= 4) {
                    return el;
                }
            }
        }
        return null;
    }

    private void prepDocument() {
        removeNodes(doc.getElementsByTag("style"));
        replaceBrs(doc.body());
        replaceNodeTags(doc.getElementsByTag("font"), "SPAN");
    }

    private Node nextNode(Node node) {
        Node next = node;
        while (next != null
                && !(next instanceof Element)
                && WHITESPACE.matcher(next.outerHtml()).matches()) {
            next = next.nextSibling();
        }
        return next;
    }

    private void replaceBrs(Element elem) {
        for (Element br : elem.getElementsByTag("br")) {
            Node next = br.nextSibling();

            boolean replaced = false;
            while ((next = nextNode(next)) != null
                    && next instanceof Element
                    && ((Element) next).tagName().equals("BR")) {
                replaced = true;
                Node brSibling = next.nextSibling();
                next.remove();
                next = brSibling;
            }

            if (replaced) {
                Element p = new Element(Tag.valueOf("p"), "");
                br.replaceWith(p);

                next = p.nextSibling();
                while (next != null) {
                    if (next instanceof Element && ((Element) next).tagName().equals("BR")) {
                        Node nextElem = nextNode(next.nextSibling());
                        if (nextElem instanceof Element
                                && ((Element) nextElem).tagName().equals("BR")) {
                            break;
                        }
                    }
                    if (!isPhrasingContent(next)) {
                        break;
                    }
                    Node sibling = next.nextSibling();
                    p.appendChild(next);
                    next = sibling;
                }

                removeWhitespaceFromEnd(p);

                if (p.parent() != null && p.parent().tagName().equals("P")) {
                    setNodeTag(p.parent(), "DIV");
                }
            }
        }
    }

    private Element setNodeTag(Element node, String tag) {
        Element replacement = new Element(Tag.valueOf(tag), "");
        while (node.childNodeSize() > 0) {
            replacement.appendChild(node.childNode(0));
        }
        node.replaceWith(replacement);
        ReadabilityData data = readabilityData.remove(node);
        if (data != null) {
            readabilityData.put(replacement, data);
        }
        for (Attribute attr : node.attributes().asList()) {
            replacement.attr(attr.getKey(), attr.getValue());
        }
        return replacement;
    }

    private void prepArticle(Element articleContent) {
        cleanStyles(articleContent);
        markDataTables(articleContent);
        fixLazyImages(articleContent);

        cleanConditionally(articleContent, "form");
        cleanConditionally(articleContent, "fieldset");
        clean(articleContent, "object");
        clean(articleContent, "embed");
        clean(articleContent, "footer");
        clean(articleContent, "link");
        clean(articleContent, "aside");
        clean(articleContent, "nav");

        int shareElementThreshold = this.charThreshold;
        for (Element topCandidate : articleContent.children()) {
            cleanMatchedNodes(topCandidate, (node, matchString) ->
                    SHARE_ELEMENTS.matcher(matchString).find()
                            && node.text().length() < shareElementThreshold
            );
        }

        clean(articleContent, "iframe");
        clean(articleContent, "input");
        clean(articleContent, "textarea");
        clean(articleContent, "select");
        clean(articleContent, "button");
        cleanHeaders(articleContent);

        cleanConditionally(articleContent, "table");
        cleanConditionally(articleContent, "ul");
        cleanConditionally(articleContent, "div");
        cleanConditionally(articleContent, "section");

        replaceNodeTags(articleContent.getElementsByTag("h1"), "h2");

        removeNodes(articleContent.getElementsByTag("p"), paragraph -> {
            int contentCount = paragraph.getElementsByTag("img").size()
                    + paragraph.getElementsByTag("embed").size()
                    + paragraph.getElementsByTag("object").size()
                    + paragraph.getElementsByTag("iframe").size();
            return contentCount == 0 && getInnerText(paragraph, false).isEmpty();
        });

        for (Element br : articleContent.getElementsByTag("br")) {
            Node next = nextNode(br.nextSibling());
            if (next instanceof Element && ((Element) next).tagName().equals("P")) {
                br.remove();
            }
        }

        for (Element table : articleContent.getElementsByTag("table")) {
            Element tbody = hasSingleTagInsideElement(table, "TBODY")
                    ? table.firstElementChild()
                    : table;
            if (tbody == null) {
                continue;
            }
            if (hasSingleTagInsideElement(tbody, "TR")) {
                Element row = tbody.firstElementChild();
                if (row == null) {
                    continue;
                }
                if (hasSingleTagInsideElement(row, "TD")) {
                    Element cell = row.firstElementChild();
                    if (cell == null) {
                        continue;
                    }
                    boolean allPhrasing = true;
                    for (Node child : cell.childNodes()) {
                        if (!isPhrasingContent(child)) {
                            allPhrasing = false;
                            break;
                        }
                    }
                    cell = setNodeTag(cell, allPhrasing ? "P" : "DIV");
                    table.replaceWith(cell);
                }
            }
        }
    }

    private void initializeNode(Element node) {
        ReadabilityData data = new ReadabilityData();

        switch (node.tagName()) {
            case "DIV":
                data.contentScore += 5;
                break;
            case "PRE":
            case "TD":
            case "BLOCKQUOTE":
                data.contentScore += 3;
                break;
            case "ADDRESS":
            case "OL":
            case "UL":
            case "DL":
            case "DD":
            case "DT":
            case "LI":
            case "FORM":
                data.contentScore -= 3;
                break;
            case "H1":
            case "H2":
            case "H3":
            case "H4":
            case "H5":
            case "H6":
            case "TH":
                data.contentScore -= 5;
                break;
        }

        data.contentScore += getClassWeight(node);
        readabilityData.put(node, data);
    }

    private Node removeAndGetNext(Node node) {
        Node nextNode = getNextNode(node, true);
        node.remove();
        return nextNode;
    }

    private Node getNextNode(Node node) {
        return getNextNode(node, false);
    }

    private Node getNextNode(Node node, boolean ignoreSelfAndKids) {
        if (!ignoreSelfAndKids && node instanceof Element) {
            Element firstChild = ((Element) node).firstElementChild();
            if (firstChild != null) {
                return firstChild;
            }
        }
        if (node instanceof Element) {
            Element nextSibling = ((Element) node).nextElementSibling();
            if (nextSibling != null) {
                return nextSibling;
            }
        }
        Node current = node;
        do {
            current = current.parent();
        } while (current != null
                && (!(current instanceof Element)
                || ((Element) current).nextElementSibling() == null));
        if (current != null) {
            return ((Element) current).nextElementSibling();
        }
        return null;
    }

    private Element grabArticle(Element page) {
        logger.debug("**** grabArticle ****");
        Document doc = this.doc;
        boolean isPaging = page != null;
        if (page == null) {
            page = doc.body();
        }

        String pageCacheHtml = page.html();

        while (true) {
            logger.debug("Starting grabArticle loop");
            boolean stripUnlikelyCandidates = flagIsActive(FLAG_STRIP_UNLIKELYS);

            List<Element> elementsToScore = new ArrayList<>();
            Element rootEl = doc.select("html").first();
            Node node = rootEl != null ? rootEl : doc;
            boolean shouldRemoveTitleHeader = true;

            while (node != null) {
                if (!(node instanceof Element el)) {
                    node = getNextNode(node);
                    continue;
                }

                if (el.tagName().equals("HTML")) {
                    articleLang = el.attr("lang");
                }

                String matchString = el.className() + " " + el.id();

                if (!isProbablyVisible(el)) {
                    logger.debug("Removing hidden node - {}", matchString);
                    node = removeAndGetNext(node);
                    continue;
                }

                if ("true".equals(el.attr("aria-modal"))
                        && "dialog".equals(el.attr("role"))) {
                    node = removeAndGetNext(node);
                    continue;
                }

                if (articleByline == null
                        && (!metadata.containsKey("byline") || metadata.get("byline") == null)
                        && isValidByline(el, matchString)) {
                    Node endOfSearch = getNextNode(node, true);
                    Node next = getNextNode(node);
                    Element itemPropNameNode = null;
                    while (next != null && next != endOfSearch) {
                        if (next instanceof Element) {
                            String itemprop = next.attr("itemprop");
                            if (itemprop.contains("name")) {
                                itemPropNameNode = (Element) next;
                                break;
                            }
                        }
                        next = getNextNode(next);
                    }
                    Element bylineSource = itemPropNameNode != null ? itemPropNameNode : el;
                    articleByline = bylineSource.text().trim();
                    node = removeAndGetNext(node);
                    continue;
                }

                if (shouldRemoveTitleHeader && headerDuplicatesTitle(el)) {
                    logger.debug("Removing header: {} {}", el.text().trim(), articleTitle.trim());
                    shouldRemoveTitleHeader = false;
                    node = removeAndGetNext(node);
                    continue;
                }

                if (stripUnlikelyCandidates) {
                    if (UNLIKELY_CANDIDATES.matcher(matchString).find()
                            && !OK_MAYBE_ITS_A_CANDIDATE.matcher(matchString).find()
                            && !hasAncestorTag(el, "table")
                            && !hasAncestorTag(el, "code")
                            && !el.tagName().equals("BODY")
                            && !el.tagName().equals("A")) {
                        logger.debug("Removing unlikely candidate - {}", matchString);
                        node = removeAndGetNext(node);
                        continue;
                    }

                    if (UNLIKELY_ROLES.contains(el.attr("role"))) {
                        logger.debug("Removing content with role {} - {}", el.attr("role"), matchString);
                        node = removeAndGetNext(node);
                        continue;
                    }
                }

                if ((el.tagName().equals("DIV")
                        || el.tagName().equals("SECTION")
                        || el.tagName().equals("HEADER")
                        || el.tagName().equals("H1")
                        || el.tagName().equals("H2")
                        || el.tagName().equals("H3")
                        || el.tagName().equals("H4")
                        || el.tagName().equals("H5")
                        || el.tagName().equals("H6"))
                        && isElementWithoutContent(el)) {
                    node = removeAndGetNext(node);
                    continue;
                }

                if (DEFAULT_TAGS_TO_SCORE.contains(el.tagName())) {
                    elementsToScore.add(el);
                }

                if (el.tagName().equals("DIV")) {
                    wrapPhrasingContentInDiv(el);
                    if (hasSingleTagInsideElement(el, "P")
                            && getLinkDensity(el) < 0.25) {
                        Element newNode = el.firstElementChild();
                        if (newNode == null) {
                            node = getNextNode(node);
                            continue;
                        }
                        el.replaceWith(newNode);
                        node = newNode;
                        elementsToScore.add(newNode);
                    } else if (!hasChildBlockElement(el)) {
                        node = setNodeTag(el, "P");
                        elementsToScore.add((Element) node);
                    }
                }

                node = getNextNode(node);
            }

            List<Element> candidates = scoreElements(elementsToScore);
            List<Element> topCandidatesList = selectTopCandidates(candidates);

            Element topCandidate = topCandidatesList.isEmpty() ? null : topCandidatesList.getFirst();
            boolean neededToCreateTopCandidate = false;
            Element parentOfTopCandidate = null;

            if (topCandidate == null || topCandidate.tagName().equals("BODY")) {
                topCandidate = new Element(Tag.valueOf("DIV"), "");
                neededToCreateTopCandidate = true;
                while (page.childNodeSize() > 0) {
                    logger.debug("Moving child out: {}", page.childNode(0));
                    topCandidate.appendChild(page.childNode(0));
                }
                page.appendChild(topCandidate);
                initializeNode(topCandidate);
            } else {
                topCandidate = refineTopCandidate(topCandidate, topCandidatesList);
                parentOfTopCandidate = topCandidate.parent();
                while (parentOfTopCandidate != null
                        && !parentOfTopCandidate.tagName().equals("BODY")
                        && parentOfTopCandidate.children().size() == 1) {
                    topCandidate = parentOfTopCandidate;
                    parentOfTopCandidate = topCandidate.parent();
                }
                if (!readabilityData.containsKey(topCandidate)) {
                    initializeNode(topCandidate);
                }
            }

            Element articleContent = new Element(Tag.valueOf("DIV"), "");
            if (isPaging) {
                articleContent.attr("id", "readability-content");
            }

            if (parentOfTopCandidate == null) {
                parentOfTopCandidate = topCandidate.parent();
            }

            double siblingScoreThreshold = Math.max(
                    10,
                    readabilityData.getOrDefault(topCandidate, new ReadabilityData()).contentScore * 0.2
            );

            collectSiblings(articleContent, topCandidate, parentOfTopCandidate,
                    siblingScoreThreshold);

            logger.debug("Article content pre-prep: {}", articleContent.html());
            prepArticle(articleContent);
            logger.debug("Article content post-prep: {}", articleContent.html());

            if (neededToCreateTopCandidate) {
                topCandidate.attr("id", "readability-page-1");
                topCandidate.addClass("page");
            } else {
                Element div = new Element(Tag.valueOf("DIV"), "");
                div.attr("id", "readability-page-1");
                div.addClass("page");
                while (articleContent.childNodeSize() > 0) {
                    div.appendChild(articleContent.childNode(0));
                }
                articleContent.appendChild(div);
            }

            logger.debug("Article content after paging: {}", articleContent.html());

            boolean parseSuccessful = true;
            int textLength = getInnerText(articleContent, true).length();
            if (textLength < this.charThreshold) {
                parseSuccessful = false;
                page.html(pageCacheHtml);
                readabilityData.clear();
                attempts.add(new Attempt(articleContent, textLength));

                if (flagIsActive(FLAG_STRIP_UNLIKELYS)) {
                    removeFlag(FLAG_STRIP_UNLIKELYS);
                } else if (flagIsActive(FLAG_WEIGHT_CLASSES)) {
                    removeFlag(FLAG_WEIGHT_CLASSES);
                } else if (flagIsActive(FLAG_CLEAN_CONDITIONALLY)) {
                    removeFlag(FLAG_CLEAN_CONDITIONALLY);
                } else {
                    attempts.sort((a, b) -> b.textLength - a.textLength);
                    if (attempts.isEmpty() || attempts.getFirst().textLength == 0) {
                        return null;
                    }
                    articleContent = attempts.getFirst().articleContent;
                    parseSuccessful = true;
                }
            }

            if (parseSuccessful) {
                List<Element> ancestors = new ArrayList<>();
                if (parentOfTopCandidate != null) {
                    ancestors.add(parentOfTopCandidate);
                }
                ancestors.add(topCandidate);
                if (parentOfTopCandidate != null) {
                    ancestors.addAll(getNodeAncestors(parentOfTopCandidate));
                }
                for (Element ancestor : ancestors) {
                    String dir = ancestor.attr("dir");
                    if (!dir.isEmpty()) {
                        articleDir = dir;
                        break;
                    }
                }
                return articleContent;
            }
        }
    }

    private List<Element> scoreElements(List<Element> elementsToScore) {
        List<Element> candidates = new ArrayList<>();

        for (Element elementToScore : elementsToScore) {
            if (elementToScore.parent() == null) {
                continue;
            }

            String innerText = getInnerText(elementToScore);
            if (innerText.length() < 25) {
                continue;
            }

            List<Element> ancestors = getNodeAncestors(elementToScore, 5);
            if (ancestors.isEmpty()) {
                continue;
            }

            double contentScore = 1;
            contentScore += innerText.split(COMMAS.pattern(), -1).length;
            contentScore += Math.min((int) Math.floor(innerText.length() / 100.0), 3);

            for (int level = 0; level < ancestors.size(); level++) {
                Element ancestor = ancestors.get(level);
                if (ancestor.parent() == null) {
                    continue;
                }

                if (!readabilityData.containsKey(ancestor)) {
                    initializeNode(ancestor);
                    candidates.add(ancestor);
                }

                double scoreDivider;
                if (level == 0) {
                    scoreDivider = 1;
                } else if (level == 1) {
                    scoreDivider = 2;
                } else {
                    scoreDivider = level * 3;
                }

                ReadabilityData data = readabilityData.get(ancestor);
                data.contentScore += contentScore / scoreDivider;
            }
        }

        return candidates;
    }

    private List<Element> selectTopCandidates(List<Element> candidates) {
        List<Element> topCandidates = new ArrayList<>();

        for (Element candidate : candidates) {
            ReadabilityData data = readabilityData.get(candidate);
            if (data == null) {
                continue;
            }

            double candidateScore = data.contentScore * (1 - getLinkDensity(candidate));
            data.contentScore = candidateScore;

            logger.debug("Candidate: {} with score {}", candidate.tagName(), candidateScore);

            int insertAt = -1;
            for (int t = 0; t < nbTopCandidates; t++) {
                if (t >= topCandidates.size()) {
                    insertAt = t;
                    break;
                }
                Element existing = topCandidates.get(t);
                ReadabilityData existingData = readabilityData.get(existing);
                if (existingData != null && candidateScore > existingData.contentScore) {
                    insertAt = t;
                    break;
                }
            }

            if (insertAt >= 0) {
                topCandidates.add(insertAt, candidate);
                while (topCandidates.size() > nbTopCandidates) {
                    topCandidates.removeLast();
                }
            }
        }

        return topCandidates;
    }

    private Element refineTopCandidate(Element topCandidate, List<Element> topCandidates) {
        List<List<Element>> alternativeCandidateAncestors = new ArrayList<>();
        ReadabilityData topData = readabilityData.get(topCandidate);

        for (int i = 1; i < topCandidates.size(); i++) {
            Element alt = topCandidates.get(i);
            ReadabilityData altData = readabilityData.get(alt);
            if (altData != null && topData != null
                    && altData.contentScore / topData.contentScore >= 0.75) {
                alternativeCandidateAncestors.add(getNodeAncestors(alt));
            }
        }

        int MINIMUM_TOPCANDIDATES = 3;
        if (alternativeCandidateAncestors.size() >= MINIMUM_TOPCANDIDATES) {
            Element parentOfTopCandidate = topCandidate.parent();
            while (parentOfTopCandidate != null
                    && !parentOfTopCandidate.tagName().equals("BODY")) {
                int listsContaining = 0;
                for (List<Element> ancestors : alternativeCandidateAncestors) {
                    if (ancestors.contains(parentOfTopCandidate)) {
                        listsContaining++;
                        if (listsContaining >= MINIMUM_TOPCANDIDATES) {
                            break;
                        }
                    }
                }
                if (listsContaining == MINIMUM_TOPCANDIDATES) {
                    topCandidate = parentOfTopCandidate;
                    break;
                }
                parentOfTopCandidate = parentOfTopCandidate.parent();
            }
        }

        if (!readabilityData.containsKey(topCandidate)) {
            initializeNode(topCandidate);
        }

        Element parentOfTopCandidate2 = topCandidate.parent();
        if (topData != null) {
            double lastScore = topData.contentScore;
            double scoreThreshold = lastScore / 3;

            while (parentOfTopCandidate2 != null
                    && !parentOfTopCandidate2.tagName().equals("BODY")) {
                if (!readabilityData.containsKey(parentOfTopCandidate2)) {
                    parentOfTopCandidate2 = parentOfTopCandidate2.parent();
                    continue;
                }
                double parentScore = readabilityData.get(parentOfTopCandidate2).contentScore;
                if (parentScore < scoreThreshold) {
                    break;
                }
                if (parentScore > lastScore) {
                    topCandidate = parentOfTopCandidate2;
                    break;
                }
                lastScore = readabilityData.get(parentOfTopCandidate2).contentScore;
                parentOfTopCandidate2 = parentOfTopCandidate2.parent();
            }
        }

        return topCandidate;
    }

    private void collectSiblings(Element articleContent, Element topCandidate,
                                 Element parentOfTopCandidate, double siblingScoreThreshold) {
        if (parentOfTopCandidate == null) {
            return;
        }

        for (int s = 0; s < parentOfTopCandidate.children().size(); s++) {
            Element sibling = parentOfTopCandidate.children().get(s);
            boolean append = false;

            logger.debug("Looking at sibling node: {}{}", sibling.tagName(), (readabilityData.containsKey(sibling) ? " with score " + readabilityData.get(sibling).contentScore : ""));

            if (sibling.equals(topCandidate)) {
                append = true;
            } else {
                double contentBonus = 0;
                if (sibling.className().equals(topCandidate.className())
                        && !topCandidate.className().isEmpty()) {
                    ReadabilityData topData = readabilityData.get(topCandidate);
                    if (topData != null) {
                        contentBonus += topData.contentScore * 0.2;
                    }
                }

                ReadabilityData siblingData = readabilityData.get(sibling);
                if (siblingData != null
                        && siblingData.contentScore + contentBonus >= siblingScoreThreshold) {
                    append = true;
                } else if (sibling.tagName().equals("P")) {
                    double linkDensity = getLinkDensity(sibling);
                    String nodeContent = getInnerText(sibling);
                    int nodeLength = nodeContent.length();

                    if (nodeLength > 80 && linkDensity < 0.25) {
                        append = true;
                    } else if (nodeLength > 0
                            && nodeLength < 80
                            && linkDensity == 0
                            && nodeContent.matches(".*\\.( |$).*")) {
                        append = true;
                    }
                }
            }

            if (append) {
                logger.debug("Appending node: {}", sibling.tagName());
                if (!ALTER_TO_DIV_EXCEPTIONS.contains(sibling.tagName())) {
                    logger.debug("Altering sibling: {} to div.", sibling.tagName());
                    sibling = setNodeTag(sibling, "DIV");
                }
                articleContent.appendChild(sibling);
                s--;
            }
        }
    }

    private Map<String, Object> getJSONLD(Document doc) {
        ObjectMapper mapper = new ObjectMapper();
        Map<String, Object> result = new HashMap<>();

        for (Element script : doc.getElementsByTag("script")) {
            if (!"application/ld+json".equals(script.attr("type"))) {
                continue;
            }
            if (!result.isEmpty()) {
                continue;
            }

            try {
                String content = script.html().replaceAll(
                        "^\\s*<!\\[CDATA\\[|]]>\\s*$", ""
                );
                Object parsed = mapper.readValue(content, Object.class);

                if (parsed instanceof List<?>) {
                    List<Map<String, Object>> list = asObjectMapList(parsed);
                    parsed = null;
                    for (Map<String, Object> item : list) {
                        String type = (String) item.get("@type");
                        if (type != null && JSON_LD_ARTICLE_TYPES.matcher(type).matches()) {
                            parsed = item;
                            break;
                        }
                    }
                    if (parsed == null) {
                        continue;
                    }
                }

                Map<String, Object> json = asObjectMap(parsed);
                if (json == null) {
                    continue;
                }

                Object context = json.get("@context");
                boolean schemaMatch = false;
                if (context instanceof String) {
                    schemaMatch = ((String) context).matches(
                            "^https?://schema\\.org/?$"
                    );
                } else {
                    Map<String, Object> contextMap = asObjectMap(context);
                    Object vocab = contextMap != null ? contextMap.get("@vocab") : null;
                    if (vocab instanceof String) {
                        schemaMatch = ((String) vocab).matches(
                                "^https?://schema\\.org/?$"
                        );
                    }
                }
                if (!schemaMatch) {
                    continue;
                }
                if (json.get("@type") == null) {
                    List<Map<String, Object>> graph = asObjectMapList(json.get("@graph"));
                    for (Map<String, Object> item : graph) {
                        String type = (String) item.get("@type");
                        if (type != null
                                && JSON_LD_ARTICLE_TYPES.matcher(type).matches()) {
                            json = item;
                            break;
                        }
                    }
                }

                String type = (String) json.get("@type");
                if (type == null || !JSON_LD_ARTICLE_TYPES.matcher(type).matches()) {
                    continue;
                }

                String name = (String) json.get("name");
                String headline = (String) json.get("headline");
                if (name != null && headline != null && !name.equals(headline)) {
                    String titleFromDoc = getArticleTitle();
                    boolean nameMatches = textSimilarity(name, titleFromDoc) > 0.75;
                    boolean headlineMatches = textSimilarity(headline, titleFromDoc) > 0.75;
                    if (headlineMatches && !nameMatches) {
                        result.put("title", headline);
                    } else {
                        result.put("title", name);
                    }
                } else if (name != null) {
                    result.put("title", name.trim());
                } else if (headline != null) {
                    result.put("title", headline.trim());
                }

                Map<String, Object> author = asObjectMap(json.get("author"));
                if (author != null) {
                    if (author.get("name") instanceof String) {
                        result.put("byline", ((String) author.get("name")).trim());
                    }
                } else {
                    List<Map<String, Object>> authors = asObjectMapList(json.get("author"));
                    String byline = authors.stream()
                            .filter(a -> a.get("name") instanceof String)
                            .map(a -> ((String) a.get("name")).trim())
                            .collect(Collectors.joining(", "));
                    if (!byline.isEmpty()) {
                        result.put("byline", byline);
                    }
                }

                if (json.get("description") instanceof String) {
                    result.put("excerpt", ((String) json.get("description")).trim());
                }
                Map<String, Object> publisher = asObjectMap(json.get("publisher"));
                if (publisher != null) {
                    if (publisher.get("name") instanceof String) {
                        result.put("siteName", ((String) publisher.get("name")).trim());
                    }
                }
                if (json.get("datePublished") instanceof String) {
                    result.put("datePublished", ((String) json.get("datePublished")).trim());
                }
            } catch (Exception e) {
                logger.debug("{}", e.getMessage());
            }
        }

        return result;
    }

    private Map<String, Object> asObjectMap(Object value) {
        if (!(value instanceof Map<?, ?> source)) {
            return null;
        }
        Map<String, Object> result = new HashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            if (entry.getKey() instanceof String key) {
                result.put(key, entry.getValue());
            }
        }
        return result;
    }

    private List<Map<String, Object>> asObjectMapList(Object value) {
        if (!(value instanceof List<?> source)) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : source) {
            Map<String, Object> map = asObjectMap(item);
            if (map != null) {
                result.add(map);
            }
        }
        return result;
    }

    private double textSimilarity(String textA, String textB) {
        if (textA == null || textB == null) {
            return 0;
        }
        String[] tokensA = textA.toLowerCase().split(TOKENIZE.pattern());
        String[] tokensB = textB.toLowerCase().split(TOKENIZE.pattern());

        Set<String> setA = new HashSet<>(Arrays.asList(tokensA));
        setA.remove("");

        if (setA.isEmpty() || tokensB.length == 0) {
            return 0;
        }

        long uniqueCount = Arrays.stream(tokensB)
                .filter(t -> !t.isEmpty())
                .filter(t -> !setA.contains(t))
                .count();

        long totalB = Arrays.stream(tokensB).filter(t -> !t.isEmpty()).count();
        if (totalB == 0) {
            return 0;
        }

        double distance = (double) uniqueCount / totalB;
        return 1 - distance;
    }

    private boolean isValidByline(Element node, String matchString) {
        String rel = node.attr("rel");
        String itemprop = node.attr("itemprop");
        int bylineLength = node.text().trim().length();
        return ("author".equals(rel)
                || itemprop.contains("author")
                || BYLINE.matcher(matchString).find())
                && bylineLength > 0
                && bylineLength < 100;
    }

    private boolean headerDuplicatesTitle(Element node) {
        if (!node.tagName().equals("H1") && !node.tagName().equals("H2")) {
            return false;
        }
        String heading = getInnerText(node, false);
        logger.debug("Evaluating similarity of header: {} {}", heading, articleTitle);
        return textSimilarity(articleTitle, heading) > 0.75;
    }

    private Map<String, Object> getArticleMetadata(Map<String, Object> jsonld) {
        Map<String, Object> metadata = new HashMap<>();
        Map<String, String> values = new HashMap<>();

        Pattern propertyPattern = Pattern.compile(
                "\\s*(article|dc|dcterm|og|twitter)\\s*:\\s*"
                        + "(author|creator|description|published_time|title|site_name)\\s*",
                Pattern.CASE_INSENSITIVE
        );

        Pattern namePattern = Pattern.compile(
                "^\\s*(?:(dc|dcterm|og|twitter|parsely|weibo:(article|webpage))\\s*[-\\\\.:]\\s*)?"
                        + "(author|creator|pub-date|publishdate|description|title|site_name)\\s*$",
                Pattern.CASE_INSENSITIVE
        );

        for (Element element : doc.getElementsByTag("meta")) {
            String elementName = element.attr("name");
            String elementProperty = element.attr("property");
            String content = element.attr("content");
            if (content.isEmpty()) {
                continue;
            }

            if (!elementProperty.isEmpty()) {
                java.util.regex.Matcher m = propertyPattern.matcher(elementProperty);
                if (m.find()) {
                    String name = m.group(0).toLowerCase().replaceAll("\\s", "");
                    values.put(name, content.trim());
                }
            }

            if (!elementName.isEmpty() && namePattern.matcher(elementName).find()) {
                String name = elementName.toLowerCase()
                        .replaceAll("\\s", "")
                        .replaceAll("\\.", ":");
                values.put(name, content.trim());
            }
        }

        String resolvedTitle = resolveMetadata(jsonld, values,
                "title",
                "dc:title", "dcterm:title", "og:title",
                "weibo:article:title", "weibo:webpage:title",
                "title", "twitter:title", "parsely-title");
        if (resolvedTitle == null) {
            resolvedTitle = getArticleTitle();
        }
        metadata.put("title", resolvedTitle);

        String articleAuthor = values.get("article:author");
        String resolvedByline = resolveMetadata(jsonld, values,
                "byline",
                "dc:creator", "dcterm:creator", "author", "parsely-author");
        if (resolvedByline == null) {
            if (articleAuthor != null && !isUrl(articleAuthor)) {
                resolvedByline = articleAuthor;
            } else {
                resolvedByline = "";
            }
        }
        metadata.put("byline", resolvedByline);

        String resolvedExcerpt = resolveMetadata(jsonld, values,
                "excerpt",
                "dc:description", "dcterm:description", "og:description",
                "weibo:article:description", "weibo:webpage:description",
                "description", "twitter:description");
        if (resolvedExcerpt == null) {
            resolvedExcerpt = "";
        }
        metadata.put("excerpt", resolvedExcerpt);

        String resolvedSiteName = resolveMetadata(jsonld, values,
                "siteName",
                "og:site_name");
        if (resolvedSiteName == null) {
            resolvedSiteName = "";
        }
        metadata.put("siteName", resolvedSiteName);

        String resolvedPublished = resolveMetadata(jsonld, values,
                "datePublished",
                "article:published_time", "parsely-pub-date", "publishdate");
        if (resolvedPublished == null) {
            resolvedPublished = "";
        }
        metadata.put("publishedTime", resolvedPublished);

        if (metadata.get("title") instanceof String) {
            metadata.put("title", unescapeHtmlEntities((String) metadata.get("title")));
        }
        if (metadata.get("byline") instanceof String) {
            metadata.put("byline", unescapeHtmlEntities((String) metadata.get("byline")));
        }
        if (metadata.get("excerpt") instanceof String) {
            metadata.put("excerpt", unescapeHtmlEntities((String) metadata.get("excerpt")));
        }
        if (metadata.get("siteName") instanceof String) {
            metadata.put("siteName", unescapeHtmlEntities((String) metadata.get("siteName")));
        }
        if (metadata.get("publishedTime") instanceof String) {
            metadata.put("publishedTime",
                    unescapeHtmlEntities((String) metadata.get("publishedTime")));
        }

        return metadata;
    }

    private boolean isUrl(String str) {
        try {
            return !new URI(str).toURL().getProtocol().isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    private static String resolveMetadata(Map<String, Object> jsonld,
                                          Map<String, String> values, String jsonldKey, String... valueKeys) {
        Object jsonldValue = jsonld.get(jsonldKey);
        if (jsonldValue instanceof String && !((String) jsonldValue).isEmpty()) {
            return (String) jsonldValue;
        }
        for (String key : valueKeys) {
            String v = values.get(key);
            if (v != null && !v.isEmpty()) {
                return v;
            }
        }
        return null;
    }

    private String unescapeHtmlEntities(String str) {
        if (str == null || str.isEmpty()) {
            return str;
        }
        Pattern hexEntity = Pattern.compile("&#x([0-9a-fA-F]+);");
        Pattern decEntity = Pattern.compile("&#([0-9]+);");
        String result = str
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&apos;", "'");
        result = hexEntity.matcher(result).replaceAll(mr -> {
            int code = Integer.parseInt(mr.group(1), 16);
            if (code == 0 || code > 0x10FFFF
                    || (code >= 0xD800 && code <= 0xDFFF)) {
                code = 0xFFFD;
            }
            return String.valueOf((char) code);
        });
        result = decEntity.matcher(result).replaceAll(mr -> {
            int code = Integer.parseInt(mr.group(1));
            if (code == 0 || code > 0x10FFFF
                    || (code >= 0xD800 && code <= 0xDFFF)) {
                code = 0xFFFD;
            }
            return String.valueOf((char) code);
        });
        return result;
    }

    private void removeNodes(List<Element> nodeList) {
        removeNodes(nodeList, null);
    }

    private void removeNodes(List<Element> nodeList, Predicate<Element> filterFn) {
        for (int i = nodeList.size() - 1; i >= 0; i--) {
            Element node = nodeList.get(i);
            if (node.parent() != null) {
                if (filterFn == null || filterFn.test(node)) {
                    node.remove();
                }
            }
        }
    }

    private void replaceNodeTags(List<Element> nodeList, String newTagName) {
        for (Element node : nodeList) {
            setNodeTag(node, newTagName);
        }
    }

    private List<Element> getNodeAncestors(Element node) {
        return getNodeAncestors(node, 0);
    }

    private List<Element> getNodeAncestors(Element node, int maxDepth) {
        List<Element> ancestors = new ArrayList<>();
        int depth = 0;
        Element current = node;
        while (current.parent() != null) {
            ancestors.add(current.parent());
            depth++;
            if (maxDepth > 0 && depth >= maxDepth) {
                break;
            }
            current = current.parent();
        }
        return ancestors;
    }

    private boolean isSingleImage(Element node) {
        while (node != null) {
            if (node.tagName().equals("IMG")) {
                return true;
            }
            if (node.children().size() != 1 || !node.text().trim().isEmpty()) {
                return false;
            }
            Element child = node.firstElementChild();
            if (child == null) {
                return false;
            }
            node = child;
        }
        return false;
    }

    private void unwrapNoscriptImages(Document doc) {
        for (Element img : doc.getElementsByTag("img")) {
            if (!hasImageAttributes(img)) {
                img.remove();
            }
        }

        for (Element noscript : doc.getElementsByTag("noscript")) {
            if (!isSingleImage(noscript)) {
                continue;
            }
            Element tmp = new Element(Tag.valueOf("div"), "");
            tmp.html(noscript.html());

            Element prevElement = noscript.previousElementSibling();
            if (isSingleImage(prevElement)) {
                Element prevImg = prevElement;
                if (!prevImg.tagName().equals("IMG")) {
                    prevImg = prevElement.getElementsByTag("img").first();
                }
                if (prevImg == null) {
                    continue;
                }

                Element newImg = tmp.getElementsByTag("img").first();
                if (newImg == null) {
                    continue;
                }

                for (Attribute attr : prevImg.attributes().asList()) {
                    if (attr.getValue().isEmpty()) {
                        continue;
                    }
                    if (attr.getKey().equals("src")
                            || attr.getKey().equals("srcset")
                            || attr.getValue().matches(".*\\.(jpg|jpeg|png|webp).*")) {
                        if (newImg.attr(attr.getKey()).equals(attr.getValue())) {
                            continue;
                        }
                        String attrName = attr.getKey();
                        if (newImg.hasAttr(attrName)) {
                            attrName = "data-old-" + attrName;
                        }
                        newImg.attr(attrName, attr.getValue());
                    }
                }
                Element replacement = tmp.firstElementChild();
                if (replacement != null) {
                    prevElement.replaceWith(replacement);
                }
            }
        }
    }

    private boolean hasImageAttributes(Element img) {
        for (Attribute attr : img.attributes().asList()) {
            switch (attr.getKey()) {
                case "src":
                case "srcset":
                case "data-src":
                case "data-srcset":
                    return true;
            }
            if (attr.getValue().matches(".*\\.(jpg|jpeg|png|webp).*")) {
                return true;
            }
        }
        return false;
    }

    private void removeScripts(Document doc) {
        removeNodes(doc.getElementsByTag("script"));
        removeNodes(doc.getElementsByTag("noscript"));
    }

    private void fixLazyImages(Element root) {
        for (Element elem : root.select("img, picture, figure")) {
            String src = elem.attr("src");
            if (!src.isEmpty() && B64_DATA_URL.matcher(src).find()) {
                java.util.regex.Matcher m = B64_DATA_URL.matcher(src);
                if (m.find()) {
                    String mimeType = m.group(1);
                    if ("image/svg+xml".equals(mimeType)) {
                        continue;
                    }
                    boolean srcCouldBeRemoved = false;
                    for (Attribute attr : elem.attributes().asList()) {
                        if (attr.getKey().equals("src")) {
                            continue;
                        }
                        if (attr.getValue().matches(".*\\.(jpg|jpeg|png|webp).*")) {
                            srcCouldBeRemoved = true;
                            break;
                        }
                    }
                    if (srcCouldBeRemoved) {
                        int b64start = m.end();
                        int b64length = src.length() - b64start;
                        if (b64length < 133) {
                            elem.removeAttr("src");
                        }
                    }
                }
            }

            boolean hasRealSrc = !src.isEmpty()
                    || (!elem.attr("srcset").isEmpty()
                    && !"null".equals(elem.attr("srcset")));
            if (hasRealSrc && !elem.className().toLowerCase().contains("lazy")) {
                continue;
            }

            for (Attribute attr : elem.attributes().asList()) {
                if (attr.getKey().equals("src")
                        || attr.getKey().equals("srcset")
                        || attr.getKey().equals("alt")) {
                    continue;
                }
                String copyTo = null;
                if (attr.getValue().matches(".*\\.(jpg|jpeg|png|webp)\\s+\\d.*")) {
                    copyTo = "srcset";
                } else if (attr.getValue().matches("^\\s*\\S+\\.(jpg|jpeg|png|webp)\\S*\\s*$")) {
                    copyTo = "src";
                }
                if (copyTo != null) {
                    if (elem.tagName().equals("IMG")
                            || elem.tagName().equals("PICTURE")) {
                        elem.attr(copyTo, attr.getValue());
                    } else if (elem.tagName().equals("FIGURE")
                            && elem.getElementsByTag("img").isEmpty()
                            && elem.getElementsByTag("picture").isEmpty()) {
                        Element img = new Element(Tag.valueOf("img"), "");
                        img.attr(copyTo, attr.getValue());
                        elem.appendChild(img);
                    }
                }
            }
        }
    }

    private void cleanClassesRecursive(Element node) {
        String className = node.className();
        if (!className.isEmpty()) {
            StringBuilder preserved = new StringBuilder();
            for (String cls : className.split("\\s+")) {
                if (classesToPreserve.contains(cls)) {
                    if (!preserved.isEmpty()) {
                        preserved.append(" ");
                    }
                    preserved.append(cls);
                }
            }
            if (!preserved.isEmpty()) {
                node.attr("class", preserved.toString());
            } else {
                node.removeAttr("class");
            }
        }
        for (Element child : node.children()) {
            cleanClassesRecursive(child);
        }
    }

    private void cleanStyles(Element e) {
        if (e == null || e.tagName().equals("svg")) {
            return;
        }
        for (String attr : PRESENTATIONAL_ATTRIBUTES) {
            e.removeAttr(attr);
        }
        if (DEPRECATED_SIZE_ATTRIBUTE_ELEMS.contains(e.tagName())) {
            e.removeAttr("width");
            e.removeAttr("height");
        }
        Element cur = e.firstElementChild();
        while (cur != null) {
            cleanStyles(cur);
            cur = cur.nextElementSibling();
        }
    }

    private double getLinkDensity(Element element) {
        int textLength = getInnerText(element).length();
        if (textLength == 0) {
            return 0;
        }
        int linkLength = 0;
        for (Element linkNode : element.getElementsByTag("a")) {
            String href = linkNode.attr("href");
            double coefficient = !href.isEmpty() && HASH_URL.matcher(href).find() ? 0.3 : 1;
            linkLength += (int) (getInnerText(linkNode).length() * coefficient);
        }
        return (double) linkLength / textLength;
    }

    private int getClassWeight(Element e) {
        if (!flagIsActive(FLAG_WEIGHT_CLASSES)) {
            return 0;
        }
        int weight = 0;
        String className = e.className();
        if (!className.isEmpty()) {
            if (NEGATIVE.matcher(className).find()) {
                weight -= 25;
            }
            if (POSITIVE.matcher(className).find()) {
                weight += 25;
            }
        }
        String id = e.id();
        if (!id.isEmpty()) {
            if (NEGATIVE.matcher(id).find()) {
                weight -= 25;
            }
            if (POSITIVE.matcher(id).find()) {
                weight += 25;
            }
        }
        return weight;
    }

    private void clean(Element e, String tag) {
        boolean isEmbed = tag.equals("object") || tag.equals("embed") || tag.equals("iframe");
        removeNodes(e.getElementsByTag(tag), element -> {
            if (isEmbed) {
                for (Attribute attr : element.attributes().asList()) {
                    if (allowedVideoRegex.matcher(attr.getValue()).find()) {
                        return false;
                    }
                }
                return !element.tagName().equals("object")
                        || !allowedVideoRegex.matcher(element.html()).find();
            }
            return true;
        });
    }

    // ======================== Conditional Cleaning ========================

    private void cleanConditionally(Element e, String tag) {
        if (!flagIsActive(FLAG_CLEAN_CONDITIONALLY)) {
            return;
        }

        removeNodes(e.getElementsByTag(tag), node -> {
            Predicate<Element> isDataTable = t ->
                    "true".equals(t.attr("_readabilityDataTable"));

            boolean isList = tag.equals("ul") || tag.equals("ol");

            if (!isList) {
                int listLength = 0;
                for (Element listNode : node.getElementsByTag("ul")) {
                    listLength += getInnerText(listNode).length();
                }
                for (Element listNode : node.getElementsByTag("ol")) {
                    listLength += getInnerText(listNode).length();
                }
                isList = (double) listLength / getInnerText(node).length() > 0.9;
            }

            if (tag.equals("table") && isDataTable.test(node)) {
                return false;
            }

            if (hasAncestorTag(node, "table", -1, isDataTable)) {
                return false;
            }

            if (hasAncestorTag(node, "code")) {
                return false;
            }

            for (Element table : node.getElementsByTag("table")) {
                if (isDataTable.test(table)) {
                    return false;
                }
            }

            int weight = getClassWeight(node);
            int contentScore = 0;

            if (weight + contentScore < 0) {
                return true;
            }

            if (getCommaCount(node) < 10) {
                int p = node.getElementsByTag("p").size();
                int img = node.getElementsByTag("img").size();
                int li = node.getElementsByTag("li").size() - 100;
                int input = node.getElementsByTag("input").size();
                double headingDensity = getTextDensity(node, Arrays.asList(
                        "h1", "h2", "h3", "h4", "h5", "h6"
                ));

                int embedCount = 0;
                for (Element embed : node.getElementsByTag("object")) {
                    if (allowedVideoRegex.matcher(embed.html()).find()) {
                        return false;
                    }
                    embedCount++;
                }
                for (Element embed : node.getElementsByTag("embed")) {
                    if (allowedVideoRegex.matcher(embed.html()).find()) {
                        return false;
                    }
                    embedCount++;
                }
                for (Element iframe : node.getElementsByTag("iframe")) {
                    for (Attribute attr : iframe.attributes().asList()) {
                        if (allowedVideoRegex.matcher(attr.getValue()).find()) {
                            return false;
                        }
                    }
                    embedCount++;
                }

                String innerText = getInnerText(node);
                if (AD_WORDS.matcher(innerText).find()
                        || LOADING_WORDS.matcher(innerText).find()) {
                    return true;
                }

                int contentLength = innerText.length();
                if (EXTRANEOUS.matcher(innerText).find() && contentLength < 100) {
                    return true;
                }
                double linkDensity = getLinkDensity(node);
                List<String> textishTags = new ArrayList<>(Arrays.asList("SPAN", "LI", "TD"));
                textishTags.addAll(DIV_TO_P_ELEMS);
                double textDensity = getTextDensity(node, textishTags);
                boolean isFigureChild = hasAncestorTag(node, "figure");

                List<String> errs = new ArrayList<>();
                if (!isFigureChild && img > 1 && (double) p / img < 0.5) {
                    errs.add("Bad p to img ratio (img=" + img + ", p=" + p + ")");
                }
                if (!isList && li > p) {
                    errs.add("Too many li's outside of a list. (li=" + li + " > p=" + p + ")");
                }
                if (input > Math.floor(p / 3.0)) {
                    errs.add("Too many inputs per p. (input=" + input + ", p=" + p + ")");
                }
                if (!isList && !isFigureChild
                        && headingDensity < 0.9
                        && contentLength < 25
                        && (img == 0 || img > 2)
                        && linkDensity > 0) {
                    errs.add("Suspiciously short. (headingDensity=" + headingDensity
                            + ", img=" + img + ", linkDensity=" + linkDensity + ")");
                }
                if (!isList
                        && weight < 25
                        && linkDensity > 0.2 + linkDensityModifier) {
                    errs.add("Low weight and a little linky. (linkDensity="
                            + linkDensity + ")");
                }
                if (weight >= 25
                        && linkDensity > 0.5 + linkDensityModifier) {
                    errs.add("High weight and mostly links. (linkDensity="
                            + linkDensity + ")");
                }
                if ((embedCount == 1 && contentLength < 75) || embedCount > 1) {
                    errs.add("Suspicious embed. (embedCount=" + embedCount
                            + ", contentLength=" + contentLength + ")");
                }
                if (img == 0 && textDensity == 0) {
                    errs.add("No useful content. (img=" + img
                            + ", textDensity=" + textDensity + ")");
                }

                boolean haveToRemove = !errs.isEmpty();

                if (isList && haveToRemove) {
                    for (Element child : node.children()) {
                        if (child.children().size() > 1) {
                            return true;
                        }
                    }
                    int liCount = node.getElementsByTag("li").size();
                    if (img == liCount) {
                        return false;
                    }
                }

                if (haveToRemove) {
                    logger.debug("Checks failed: {}", String.join("; ", errs));
                }
                return haveToRemove;
            }
            return false;
        });
    }

    private void cleanMatchedNodes(Element e, java.util.function.BiFunction<Element, String, Boolean> filter) {
        Node endOfSearch = getNextNode(e, true);
        Node next = getNextNode(e);
        while (next != null && next != endOfSearch) {
            if (next instanceof Element el) {
                if (filter.apply(el, el.className() + " " + el.id())) {
                    next = removeAndGetNext(next);
                } else {
                    next = getNextNode(next);
                }
            } else {
                next = getNextNode(next);
            }
        }
    }

    private void cleanHeaders(Element e) {
        List<Element> headingNodes = new ArrayList<>();
        headingNodes.addAll(e.getElementsByTag("h1"));
        headingNodes.addAll(e.getElementsByTag("h2"));
        removeNodes(headingNodes, node -> {
            boolean shouldRemove = getClassWeight(node) < 0;
            if (shouldRemove) {
                logger.debug("Removing header with low class weight: {}", node.tagName());
            }
            return shouldRemove;
        });
    }

    private void markDataTables(Element root) {
        for (Element table : root.getElementsByTag("table")) {
            String role = table.attr("role");
            if ("presentation".equals(role)) {
                table.attr("_readabilityDataTable", "false");
                continue;
            }
            String datatable = table.attr("datatable");
            if ("0".equals(datatable)) {
                table.attr("_readabilityDataTable", "false");
                continue;
            }
            String summary = table.attr("summary");
            if (!summary.isEmpty()) {
                table.attr("_readabilityDataTable", "true");
                continue;
            }
            List<Element> captions = table.getElementsByTag("caption");
            if (!captions.isEmpty() && captions.getFirst().childNodeSize() > 0) {
                table.attr("_readabilityDataTable", "true");
                continue;
            }
            if (!table.getElementsByTag("col").isEmpty()
                    || !table.getElementsByTag("colgroup").isEmpty()
                    || !table.getElementsByTag("tfoot").isEmpty()
                    || !table.getElementsByTag("thead").isEmpty()
                    || !table.getElementsByTag("th").isEmpty()) {
                table.attr("_readabilityDataTable", "true");
                continue;
            }
            if (!table.getElementsByTag("table").isEmpty()) {
                table.attr("_readabilityDataTable", "false");
                continue;
            }
            RowColCount sizeInfo = getRowAndColumnCount(table);
            if (sizeInfo.columns == 1 || sizeInfo.rows == 1) {
                table.attr("_readabilityDataTable", "false");
                continue;
            }
            if (sizeInfo.rows >= 10 || sizeInfo.columns > 4) {
                table.attr("_readabilityDataTable", "true");
                continue;
            }
            boolean isDataTable = sizeInfo.rows * sizeInfo.columns > 10;
            table.attr("_readabilityDataTable", Boolean.toString(isDataTable));
        }
    }

    private record RowColCount(int rows, int columns) {
    }

    private RowColCount getRowAndColumnCount(Element table) {
        int rows = 0;
        int columns = 0;
        for (Element tr : table.getElementsByTag("tr")) {
            String rowspanStr = tr.attr("rowspan");
            int rowspan = rowspanStr.isEmpty() ? 0 : Integer.parseInt(rowspanStr);
            rows += rowspan > 0 ? rowspan : 1;

            int columnsInThisRow = 0;
            for (Element td : tr.getElementsByTag("td")) {
                String colspanStr = td.attr("colspan");
                int colspan = colspanStr.isEmpty() ? 0 : Integer.parseInt(colspanStr);
                columnsInThisRow += colspan > 0 ? colspan : 1;
            }
            columns = Math.max(columns, columnsInThisRow);
        }
        return new RowColCount(rows, columns);
    }

    private String getInnerText(Element e) {
        return getInnerText(e, true);
    }

    private String getInnerText(Element e, boolean normalizeSpaces) {
        String textContent = e.text().trim();
        if (normalizeSpaces) {
            return NORMALIZE.matcher(textContent).replaceAll(" ");
        }
        return textContent;
    }

    private int getCommaCount(Element e) {
        int count = 0;
        String text = getInnerText(e);
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == ',') {
                count++;
            }
        }
        return count;
    }

    private boolean hasSingleTagInsideElement(Element element, String tag) {
        Element child = element.firstElementChild();
        if (element.children().size() != 1
                || child == null
                || !child.tagName().equals(tag)) {
            return false;
        }
        for (Node nodeChild : element.childNodes()) {
            if (nodeChild instanceof TextNode textNode
                    && HAS_CONTENT.matcher(textNode.text()).find()) {
                return false;
            }
        }
        return true;
    }

    private boolean isElementWithoutContent(Node node) {
        if (!(node instanceof Element el)) {
            return false;
        }
        if (!el.text().trim().isEmpty()) {
            return false;
        }
        return el.children().isEmpty()
                || el.children().size() == el.getElementsByTag("br").size()
                + el.getElementsByTag("hr").size();
    }

    private boolean hasChildBlockElement(Element element) {
        return someNode(element.childNodes(), child -> {
            if (child instanceof Element) {
                String tagName = ((Element) child).tagName();
                if (DIV_TO_P_ELEMS.contains(tagName)) {
                    return true;
                }
                return hasChildBlockElement((Element) child);
            }
            return false;
        });
    }

    private boolean isPhrasingContent(Node node) {
        if (node instanceof TextNode) {
            return true;
        }
        if (!(node instanceof Element el)) {
            return false;
        }
        if (PHRASING_ELEMS.contains(el.tagName())) {
            return true;
        }
        if ((el.tagName().equals("A")
                || el.tagName().equals("DEL")
                || el.tagName().equals("INS"))) {
            return everyNode(el.childNodes(), this::isPhrasingContent);
        }
        return false;
    }

    private void removeWhitespaceFromEnd(Element element) {
        Node child = element.lastChild();
        while (isWhitespace(child)) {
            child.remove();
            child = element.lastChild();
        }
    }

    private void removeWhitespaceFromStart(Element element) {
        Node child = element.firstChild();
        while (isWhitespace(child)) {
            child.remove();
            child = element.firstChild();
        }
    }

    private boolean isWhitespace(Node node) {
        if (node instanceof TextNode) {
            return ((TextNode) node).text().trim().isEmpty();
        }
        if (node instanceof Element) {
            return ((Element) node).tagName().equals("BR");
        }
        return false;
    }

    private boolean hasAncestorTag(Node node, String tagName) {
        return hasAncestorTag(node, tagName, 3, null);
    }

    private boolean hasAncestorTag(Node node, String tagName, int maxDepth,
                                   Predicate<Element> filterFn) {
        tagName = tagName.toUpperCase();
        int depth = 0;
        Node current = node;
        Node parent = current.parent();
        while (parent != null) {
            if (maxDepth > 0 && depth > maxDepth) {
                return false;
            }
            if (parent instanceof Element parentEl) {
                if (parentEl.tagName().equals(tagName)
                        && (filterFn == null || filterFn.test(parentEl))) {
                    return true;
                }
            }
            current = parent;
            parent = current.parent();
            depth++;
        }
        return false;
    }

    private double getTextDensity(Element e, List<String> tags) {
        int textLength = getInnerText(e, true).length();
        if (textLength == 0) {
            return 0;
        }
        int childrenLength = 0;
        for (String tag : tags) {
            for (Element child : e.getElementsByTag(tag)) {
                childrenLength += getInnerText(child, true).length();
            }
        }
        return (double) childrenLength / textLength;
    }

    private boolean flagIsActive(int flag) {
        return (this.flags & flag) > 0;
    }

    private void removeFlag(int flag) {
        this.flags = this.flags & ~flag;
    }

    private boolean isProbablyVisible(Element node) {
        String style = node.attr("style");
        if (style.contains("display: none") || style.contains("display:none")) {
            return false;
        }
        if (style.contains("visibility: hidden")
                || style.contains("visibility:hidden")) {
            return false;
        }
        if (node.hasAttr("hidden")) {
            return false;
        }
        String ariaHidden = node.attr("aria-hidden");
        return !"true".equals(ariaHidden)
                || node.className().contains("fallback-image");
    }

    private boolean someNode(List<Node> nodeList, Predicate<Node> fn) {
        for (Node node : nodeList) {
            if (fn.test(node)) {
                return true;
            }
        }
        return false;
    }

    private boolean everyNode(List<Node> nodeList, Predicate<Node> fn) {
        for (Node node : nodeList) {
            if (!fn.test(node)) {
                return false;
            }
        }
        return true;
    }

    private void wrapPhrasingContentInDiv(Element div) {
        if (!div.tagName().equals("DIV")) {
            return;
        }

        int i = 0;
        while (i < div.childNodeSize()) {
            Node childNode = div.childNode(i);
            if (isPhrasingContent(childNode)) {
                Element p = new Element(Tag.valueOf("p"), "");
                while (i < div.childNodeSize()
                        && isPhrasingContent(div.childNode(i))) {
                    Node current = div.childNode(i);
                    current.remove();
                    p.appendChild(current);
                }
                removeWhitespaceFromEnd(p);
                removeWhitespaceFromStart(p);
                if (p.childNodeSize() > 0) {
                    div.insertChildren(i - p.childNodeSize() + 1, Collections.singletonList(p));
                }
            }
            i++;
        }
    }

}
