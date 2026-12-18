package com.wiggli.gozofootball;

import java.util.List;

final class MatchdayFocus {
    private MatchdayFocus() {}

    static String replacement(String remembered, int previousIndex, List<String> visible) {
        if (visible.contains(remembered)) return remembered;
        if (visible.isEmpty()) return null;
        return visible.get(Math.max(0, Math.min(previousIndex, visible.size() - 1)));
    }
}
