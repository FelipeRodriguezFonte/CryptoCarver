package com.cryptocarver.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** The pages opened in this session, in order, to go back and forward as in a browser. */
public final class NavigationTrail {
    private static final int LIMIT = 50;

    private final List<String> pages = new ArrayList<>();
    private int position = -1;

    /** Opening a page after going back forgets the pages that were ahead; opening the current one again changes nothing. */
    public void visit(String page) {
        if (page == null || page.isBlank() || Objects.equals(current(), page)) return;
        pages.subList(position + 1, pages.size()).clear();
        pages.add(page);
        if (pages.size() > LIMIT) pages.remove(0);
        position = pages.size() - 1;
    }

    public Optional<String> back() { return move(-1); }

    public Optional<String> forward() { return move(1); }

    public boolean canGoBack() { return position > 0; }

    public boolean canGoForward() { return position < pages.size() - 1; }

    private Optional<String> move(int step) {
        int target = position + step;
        if (target < 0 || target >= pages.size()) return Optional.empty();
        position = target;
        return Optional.of(pages.get(position));
    }

    private String current() { return position < 0 ? null : pages.get(position); }
}
