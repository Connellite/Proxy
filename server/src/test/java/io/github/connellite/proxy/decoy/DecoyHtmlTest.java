package io.github.connellite.proxy.decoy;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DecoyHtmlTest {

    private final DecoyHtml html = new DecoyHtml();

    @Test
    void homePageUsesTheConfiguredTitleAndRewritesLocalLinks() {
        String page = html.page("# Welcome\n\nSee [About](about.md) and [web](https://example.com/a.md).\n",
                true, html.fallbackTitle("Site & Co", "# Welcome\n"), "/favicon.png", "image/png");

        assertThat(page).contains("<title>Site &amp; Co</title>");
        assertThat(page).contains("<h1>Welcome</h1>");
        assertThat(page).contains("href=\"/about\"");
        assertThat(page).contains("href=\"https://example.com/a.md\"");
        String pictured = html.page("![Malz](malt.png) ![Hopfen](./hopfen.png)\n", true, "Home", null, null);
        assertThat(pictured).contains("src=\"/malt.png\"").contains("src=\"/hopfen.png\"");
        assertThat(page).contains("<link rel=\"icon\" href=\"/favicon.png\" type=\"image/png\">");
        assertThat(page).contains("<meta charset=\"utf-8\">");
    }

    @Test
    void otherPageUsesItsHeadingAndAMissingTitleFallsBackToTheHomeHeading() {
        String fallback = html.fallbackTitle(null, "# Welcome\n");
        String page = html.page("# About us\n\n[Home](./index.md)\n", false, fallback, null, null);

        assertThat(fallback).isEqualTo("Welcome");
        assertThat(page).contains("<title>About us</title>");
        assertThat(page).contains("href=\"/\"");
        assertThat(page).doesNotContain("rel=\"icon\"");
    }

    @Test
    void emptyTitleAndEmptyHomeUseHome() {
        assertThat(html.fallbackTitle("  ", null)).isEqualTo(DecoyHtml.FALLBACK_TITLE);
        String page = html.page("Just a paragraph.\n", true, DecoyHtml.FALLBACK_TITLE, null, null);
        assertThat(page).contains("<title>Home</title>");
        assertThat(page).contains("<p>Just a paragraph.</p>");
    }

    @Test
    void notFoundUsesTheSameDocumentShell() {
        String page = html.notFound("/favicon.svg", "image/svg+xml");

        assertThat(page).contains("<title>Not found</title>");
        assertThat(page).contains("<p>Not found</p>");
        assertThat(page).contains("<link rel=\"icon\" href=\"/favicon.svg\" type=\"image/svg+xml\">");
    }

    @Test
    void uploadedHtmlKeepsAbsoluteLinksAndRootsLocalOnes() {
        String page = html.prepareHtml("<img src=\"malt.png\"><a href=\"./about.html\">About</a><a href=\"https://example.com\">web</a>");

        assertThat(page).contains("src=\"/malt.png\"");
        assertThat(page).contains("href=\"/about.html\"");
        assertThat(page).contains("href=\"https://example.com\"");
    }
}
