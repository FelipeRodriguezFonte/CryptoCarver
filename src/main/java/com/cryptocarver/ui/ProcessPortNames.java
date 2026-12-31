package com.cryptocarver.ui;

import com.cryptocarver.service.ErrorWords;
import com.cryptocarver.service.I18nService;

import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What an input of a block is called on screen. The files and the command line keep its internal name. */
final class ProcessPortNames {
    private static final Pattern NAMED = Pattern.compile("port '(\\w+)'");

    private ProcessPortNames() { }

    static String of(String port) {
        ResourceBundle bundle = I18nService.getInstance().getBundle();
        String key = "module.process.port." + port;
        return bundle != null && bundle.containsKey(key) ? bundle.getString(key) : port;
    }

    /** An error of the engine in the language of the interface, with the inputs called as the block calls them. */
    static String localize(String error) {
        if (error == null) return null;
        return ErrorWords.localize(NAMED.matcher(error)
                .replaceAll(found -> Matcher.quoteReplacement("port '" + of(found.group(1)) + "'")));
    }
}
