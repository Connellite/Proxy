package io.github.connellite.proxy.client.messages;

import com.google.gwt.i18n.client.LocalizableResource.DefaultLocale;
import com.google.gwt.i18n.client.LocalizableResource.Key;
import com.google.gwt.i18n.client.Messages;

@DefaultLocale("en")
public interface DecoyMessages extends Messages {

    @Key("title")
    String title();

    @Key("hint")
    String hint();

    @Key("enable")
    String enable();

    @Key("pageTitle")
    String pageTitle();

    @Key("pageTitleHint")
    String pageTitleHint();

    @Key("saveTitle")
    String saveTitle();

    @Key("saved")
    String saved();

    @Key("markdown")
    String markdown();

    @Key("markdownHint")
    String markdownHint();

    @Key("upload")
    String upload();

    @Key("chooseFile")
    String chooseFile();

    @Key("uploaded")
    String uploaded(String name);

    @Key("pagesHint")
    String pagesHint();

    @Key("colFile")
    String colFile();

    @Key("colUrl")
    String colUrl();

    @Key("colSize")
    String colSize();

    @Key("colModified")
    String colModified();

    @Key("colAction")
    String colAction();

    @Key("removePage")
    String removePage(String name);

    @Key("removedPage")
    String removedPage(String name);

    @Key("images")
    String images();

    @Key("imagesHint")
    String imagesHint();

    @Key("removeImage")
    String removeImage(String name);

    @Key("removedImage")
    String removedImage(String name);

    @Key("favicon")
    String favicon();

    @Key("faviconHint")
    String faviconHint();

    @Key("faviconNone")
    String faviconNone();

    @Key("faviconPresent")
    String faviconPresent(String name, String size, String modified);

    @Key("removeFavicon")
    String removeFavicon();

    @Key("removedFavicon")
    String removedFavicon();
}
